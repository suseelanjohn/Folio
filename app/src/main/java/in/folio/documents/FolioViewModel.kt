package `in`.folio.documents

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class ScreenState(
    val session:FolioState?=null,
    val demo:Boolean=false,
    val busy:Boolean=false,
    val notice:String="",
    val url:String="",
    val demoUsers:List<JSONObject> = emptyList(),
    val page:String="home",
    val detail:String?=null,
    val filter:String="All"
)
internal class FolioViewModel(application:Application):AndroidViewModel(application) {
    private val repo=FolioRepository(application)
    private val _ui=MutableStateFlow(ScreenState(url=repo.serverUrl,demoUsers=repo.demoUsers))
    val ui:StateFlow<ScreenState> = _ui.asStateFlow()
    fun notice(t:String){_ui.update{it.copy(notice=t)}}
    fun config(url:String):Boolean=try{repo.configure(url);_ui.update{it.copy(url=repo.serverUrl,notice="Server address saved.")};true}catch(e:Exception){notice(e.message?:"Invalid address.");false}
    fun demo(id:String){if(_ui.value.busy)return;_ui.update{it.copy(session=repo.demoLogin(id),demo=true,page="home",detail=null,filter="All",demoUsers=repo.demoUsers,notice="")}}
    fun navigate(p:String,filter:String="All"){if(!_ui.value.busy)_ui.update{it.copy(page=p,detail=null,filter=filter)}}
    fun filter(f:String){_ui.update{it.copy(filter=f)}}
    fun detail(id:String){if(!_ui.value.busy)_ui.update{it.copy(page="detail",detail=id)}}
    fun resetDemo(){if(_ui.value.busy)return;repo.resetDemo();_ui.update{it.copy(session=null,demo=false,page="home",detail=null,demoUsers=repo.demoUsers,notice="Sample data reset.")}}
    fun login(name:String,email:String,password:String,register:Boolean)=task {
        val s=repo.login(name,email,password,register)
        _ui.update{it.copy(session=s,demo=false,page="home",detail=null,filter="All")}
    }
    fun refresh()=task {
        val s=repo.refresh();_ui.update{it.copy(session=s,notice="Updated from server.")}
    }
    fun submit(d:JSONObject,files:List<Uri> = emptyList(),onDone:()->Unit={})=task {
        if(files.isNotEmpty())d.put("attachments",repo.readAttachments(files))
        val s=repo.action(d)
        _ui.update{it.copy(session=s,demoUsers=repo.demoUsers,page=if(d.str("action")=="create")"jobs" else it.page,detail=if(d.str("action")=="create")null else it.detail,notice="Saved successfully.")}
        onDone()
    }
    fun download(uri:Uri,file:JSONObject)=task {
        repo.saveAttachment(uri,file);notice("Attachment saved.")
    }
    fun logout()=task {
        repo.logout();_ui.update{it.copy(session=null,demo=false,page="home",detail=null,demoUsers=repo.demoUsers,notice="")}
    }
    private fun task(block:suspend ()->Unit){
        if(_ui.value.busy)return
        _ui.update{it.copy(busy=true,notice="")}
        viewModelScope.launch {
            try{block()}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){
                if(e is ApiException&&e.code==401){repo.clearSession();_ui.update{it.copy(session=null,demo=false,page="home",detail=null)}}
                notice(e.message?:"Unable to complete the request.")
            }
            finally{_ui.update{it.copy(busy=false)}}
        }
    }
}
