package `in`.folio.documents

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.io.ByteArrayOutputStream

internal class ApiException(val code:Int,message:String):Exception(message)
internal class FolioRepository(private val context:Context) {
    private val prefs=context.getSharedPreferences("folio_v2",Context.MODE_PRIVATE)
    private var token=""
    private var demoId:String?=null
    private var demo=DemoEngine(runCatching{JSONObject(prefs.getString("demo_state",null)!!)}.getOrElse{DemoEngine.seed()})
    var serverUrl:String=prefs.getString("server_url","")?:""; private set
    val demoUsers get()=demo.users().map{it.copyJson()}
    val isDemo get()=demoId!=null

    fun configure(raw:String) {
        val uri=URI(raw.trim())
        require(uri.scheme in listOf("http","https") && uri.host!=null && uri.userInfo==null && uri.query==null && uri.fragment==null && uri.path in listOf("","/")) {"Enter a server URL, e.g. https://folio.example.com"}
        if(uri.scheme=="http") {
            val host=uri.host
            val octets=host.split(".").map{it.toIntOrNull()}
            val ip=octets.size==4&&octets.all{it!=null && it in 0..255}
            val privateIp=ip&&(octets[0]==10||octets[0]==127||(octets[0]==192&&octets[1]==168)||(octets[0]==172&&octets[1]!! in 16..31))
            require(BuildConfig.DEBUG&&(privateIp||host=="localhost")){"HTTP allowed only in debug builds on a private LAN. Use HTTPS elsewhere."}
        }
        serverUrl=uri.scheme+"://"+uri.rawAuthority
        prefs.edit().putString("server_url",serverUrl).apply()
    }
    fun demoLogin(id:String):FolioState { token="";demoId=id;return demo.scope(id) }
    fun resetDemo(){demo=DemoEngine();prefs.edit().remove("demo_state").apply();demoId=null}
    suspend fun login(name:String,email:String,password:String,register:Boolean):FolioState {
        require(serverUrl.isNotBlank()){ "Configure your Folio server first." }
        val d=json("name" to name,"email" to email,"password" to password)
        val res=request(if(register) "/api/register" else "/api/login",d,false)
        token=res.str("token");require(token.isNotBlank()){"No session returned by server."}
        demoId=null
        return FolioState(res.apply{remove("token")})
    }
    suspend fun refresh():FolioState = demoId?.let{demo.scope(it)} ?: FolioState(request("/api/state"))
    suspend fun action(d:JSONObject):FolioState {
        val id=demoId
        if(id!=null){
            val previous=demo.db.copyJson()
            val result=demo.apply(id,d)
            val saved=withContext(Dispatchers.IO){prefs.edit().putString("demo_state",demo.db.toString()).commit()}
            if(!saved){demo.db=previous;error("Could not save demo data.")}
            return result
        }
        return FolioState(request("/api/action",d))
    }
    suspend fun logout() {
        if(demoId==null&&token.isNotBlank())runCatching{request("/api/logout",JSONObject())}
        token="";demoId=null
    }
    fun clearSession(){token="";demoId=null}
    private suspend fun request(path:String,body:JSONObject?=null,auth:Boolean=true):JSONObject = withContext(Dispatchers.IO){
        require(serverUrl.isNotBlank()){"Configure the server address."}
        val c=URI(serverUrl+path).toURL().openConnection() as HttpURLConnection
        try {
            c.connectTimeout=15_000;c.readTimeout=35_000;c.instanceFollowRedirects=false
            c.setRequestProperty("Accept","application/json")
            if(auth&&token.isNotBlank())c.setRequestProperty("Authorization","Bearer "+token)
            if(body!=null){
                c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8")
                val bytes=body.toString().toByteArray(Charsets.UTF_8);require(bytes.size<=10_000_000){"Request exceeds server upload limit."}
                c.setFixedLengthStreamingMode(bytes.size);c.outputStream.use{it.write(bytes)}
            }
            val status=c.responseCode
            val stream=if(status in 200..299)c.inputStream else c.errorStream
            val text=stream?.bufferedReader(Charsets.UTF_8)?.use{it.readText()}?:""
            val res=runCatching{JSONObject(text)}.getOrElse{JSONObject()}
            if(status !in 200..299)throw ApiException(status,res.str("error").ifBlank{"Server returned HTTP $status"})
            require(res.length()>0){"Server did not return a Folio response."}
            res
        }finally{c.disconnect()}
    }
    suspend fun readAttachments(uris:List<Uri>):JSONArray=withContext(Dispatchers.IO){
        require(uris.size<=3){"Choose no more than three files."}
        val resolver=context.contentResolver
        array(uris.map{uri->
            val mime=resolver.getType(uri)?:"";require(mime in listOf("application/pdf","image/jpeg","image/png")){"Use PDF, JPEG or PNG."}
            val name=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null}?.take(120) ?: "Attachment"
            val bytes=resolver.openInputStream(uri)?.use{input->
                val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
                while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=2_000_000){"Each file must be at most 2 MB."};out.write(buffer,0,n)}
                out.toByteArray()
            }?:error("File could not be opened.")
            require(bytes.isNotEmpty()){"Empty file."}
            json("name" to name,"type" to mime,"data" to Base64.encodeToString(bytes,Base64.NO_WRAP))
        })
    }
    suspend fun saveAttachment(uri:Uri,attachment:JSONObject)=withContext(Dispatchers.IO){
        val bytes=Base64.decode(attachment.str("data"),Base64.DEFAULT)
        context.contentResolver.openOutputStream(uri)?.use{it.write(bytes)}?:error("Unable to save file.")
    }
}
