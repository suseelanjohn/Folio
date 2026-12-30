package `in`.folio.documents

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.text.NumberFormat

internal val statuses = listOf("Submitted","Assigned","Prepared","Filed","Processing","Ready","Payment review","Paid","Dispatched","Closed")
internal val documentTypes = listOf("Judgment / Award","Order","Deposition","Exhibits","Petition","Counter / Written statement","Charge sheet","Other permitted record")
internal val initialCourts = listOf("Tirunelveli | MACT","Tirunelveli | Principal District Court","Tirunelveli | Judicial Magistrate Court","Tenkasi | District Court","Thoothukudi | District Court","Kanniyakumari | District Court","Madurai | High Court Bench")
internal val roles = listOf("applicant","admin","agent","monitor")
internal fun roleLabel(role: String) = when(role) {"applicant"->"Applicant";"admin"->"Administrator";"agent"->"Court agent";"monitor"->"Monitoring team";else->role}
internal fun json(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply { pairs.forEach { (k,v) -> put(k,v ?: JSONObject.NULL) } }
internal fun array(xs: Iterable<*>): JSONArray = JSONArray().apply { xs.forEach { put(it ?: JSONObject.NULL) } }
internal fun JSONObject.str(k:String) = if(isNull(k)) "" else optString(k,"")
internal fun JSONObject.list(k:String): List<String> = optJSONArray(k)?.let{ a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
internal fun JSONObject.objects(k:String): List<JSONObject> = optJSONArray(k)?.let{ a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } } ?: emptyList()
internal fun JSONObject.obj(k:String) = optJSONObject(k) ?: JSONObject()
internal fun JSONObject.arr(k:String): JSONArray = optJSONArray(k) ?: JSONArray().also { put(k,it) }
internal fun JSONObject.copyJson() = JSONObject(toString())
internal fun JSONObject.days(now:Long=System.currentTimeMillis()): Long {
    val end = if(str("status")=="Closed" && optLong("closedAt")>0) optLong("closedAt") else now
    return ((end-optLong("created",now))/86_400_000L).coerceAtLeast(0)
}
internal fun JSONObject.overdue(now:Long=System.currentTimeMillis()) = str("status")!="Closed" && days(now)>30
internal fun JSONObject.total() = objects("expenses").sumOf{it.optDouble("amount",0.0)}
internal fun money(amount:Double):String = NumberFormat.getCurrencyInstance(Locale("en","IN")).format(amount)
internal fun displayDate(ms:Long) = if(ms<=0) "—" else Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM yyyy",Locale.ENGLISH))
internal fun today() = LocalDate.now().toString()
internal data class FolioState(val raw:JSONObject) {
    val me get() = raw.obj("me")
    val users get() = raw.objects("users")
    val courts get() = raw.list("courts")
    val jobs get() = raw.objects("jobs")
    val role get() = me.str("role")
    val uid get() = me.str("id")
    fun userName(id:String) = users.firstOrNull{it.str("id")==id}?.str("name") ?: "Unassigned"
}
