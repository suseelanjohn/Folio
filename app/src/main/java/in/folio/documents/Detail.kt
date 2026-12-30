package `in`.folio.documents

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate

internal data class ActionSpec(val cmd:String,val title:String,val jobId:String="",val accept:Boolean?=null)

@Composable internal fun JobDetail(s:FolioState,j:JSONObject,vm:FolioViewModel,busy:Boolean,action:(ActionSpec)->Unit){
    val st=j.str("status");val id=j.str("id");val agent=s.role=="agent"&&j.str("agent")==s.uid;val owner=s.role=="applicant"&&j.str("owner")==s.uid
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        IconButton(onClick={vm.navigate("jobs")},modifier=Modifier.semantics { contentDescription="Back to applications" }){FolioIcon("back")}
        Column(Modifier.weight(1f)){Eyebrow(id);Text(j.str("case"),style=MaterialTheme.typography.headlineMedium)}
        StatusChip(st,j.overdue())
    }
    if(j.overdue())Notice("Open for ${j.days()} days · Mandatory monitoring review required.",true)
    Panel{
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){FolioIcon("courts");Column{Text(j.str("court"),style=MaterialTheme.typography.titleMedium);if(j.str("cause").isNotBlank())Muted(j.str("cause"))}}
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(1f)){Eyebrow("Official CA number");Text(j.str("ca").ifBlank{"Not yet filed"})}
            Column(Modifier.weight(1f)){Eyebrow("Assigned agent");Text(s.userName(j.str("agent")))}
        }
        Eyebrow("Documents");Text(j.list("docs").joinToString(", ")+" · ${j.optInt("copies",1)} set(s)")
        Eyebrow("Delivery");Text(j.str("delivery"));if(j.str("address").isNotBlank())Muted(j.str("address"))
        if(j.str("notes").isNotBlank())Muted(j.str("notes"))
        if(j.str("tracking").isNotBlank())Notice("Dispatch / collection reference: "+j.str("tracking"))
        val attachments=j.objects("attachments")+j.objects("filingProof")+j.objects("readyProof")+j.objects("dispatchProof")
        if(attachments.isNotEmpty()){Eyebrow("Attached documents");AttachmentList(attachments,vm)}
    }
    Panel{
        Text("Application journey",style=MaterialTheme.typography.titleLarge)
        val current=statuses.indexOf(st)
        val displayStages=listOf("Request submitted","Agent assigned","Application prepared","Filed before court","Court processing","Copies ready","Payment verification","Payment received","Dispatched / collection","Job closed")
        displayStages.forEachIndexed{i,label->
            val complete=i<current||st=="Closed"
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.Top){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.size(20.dp).background(if(complete)MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface,CircleShape).border(if(i==current&&!complete)5.dp else 1.dp,if(complete)MaterialTheme.colorScheme.secondary else if(i==current)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,CircleShape),contentAlignment=Alignment.Center){if(complete)Text("✓",color=MaterialTheme.colorScheme.onSecondary,fontSize=11.sp,fontWeight=FontWeight.Bold)}
                    if(i!=displayStages.lastIndex)Box(Modifier.width(1.dp).height(19.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
                Column(Modifier.weight(1f)){Text(label,style=MaterialTheme.typography.bodyMedium,fontWeight=if(i==current)FontWeight.Bold else FontWeight.Medium,color=if(i>current)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)}
                if(i==current&&st!="Closed")Muted("Current")
            }
        }
    }
    Panel{
        Text("Expense statement",style=MaterialTheme.typography.titleLarge)
        val expenses=j.objects("expenses")
        if(expenses.isEmpty())Muted("No expenses recorded.")
        expenses.forEach{e->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){Text(e.str("name"),Modifier.weight(1f));Text(money(e.optDouble("amount",0.0)),fontWeight=FontWeight.SemiBold)}
            AttachmentList(e.objects("proof"),vm)
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("Total payable",fontWeight=FontWeight.Medium);Text(money(j.total()),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)}
        Muted(if(statuses.indexOf(st)<5)"Payment only after copies are ready." else "Final expense statement.")
        if(j.str("paymentRef").isNotBlank())Muted("Payment reference: "+j.str("paymentRef"))
    }
    Panel{
        Text("Available actions",style=MaterialTheme.typography.titleLarge)
        val available=buildList<Pair<ActionSpec,Boolean>> {
            if(s.role=="admin"&&st !in listOf("Closed","Dispatched"))add(ActionSpec("assign",if(j.str("agent").isBlank())"Allocate agent" else "Reallocate agent",id) to true)
            if(agent&&st in listOf("Assigned","Prepared","Filed","Processing")){
                add(ActionSpec("advance",when(st){"Assigned"->"Mark prepared";"Prepared"->"Record court filing";"Filed"->"Begin court processing";else->"Mark copies ready"},id) to true)
                add(ActionSpec("expense","+ Record expense",id) to false)
            }
            if((agent||s.role=="admin")&&st!="Closed")add(ActionSpec("note","Add progress note",id) to false)
            if(owner&&st=="Ready")add(ActionSpec("payment","Submit payment reference",id) to true)
            if(s.role=="admin"&&st=="Payment review"){
                add(ActionSpec("payment_check","Verify payment received",id,true) to true)
                add(ActionSpec("payment_check","Reject payment reference",id,false) to false)
            }
            if(agent&&st=="Paid")add(ActionSpec("dispatch","Record dispatch / collection",id) to true)
            if(owner&&st=="Dispatched")add(ActionSpec("close","Confirm receipt & close",id) to true)
            if(owner&&st=="Closed"&&!j.has("rating"))add(ActionSpec("rate","Rate your agent",id) to true)
            if(s.role in listOf("monitor","admin")&&j.overdue())add(ActionSpec("review","Record monitoring review",id) to true)
            if(owner&&st!="Closed")add(ActionSpec("issue","Report an issue",id) to false)
        }
        available.forEach{(spec,primary)->if(primary)Primary(spec.title,!busy){action(spec)} else Secondary(spec.title,!busy){action(spec)}}
        if(available.isEmpty())Muted("No action required at this stage.")
    }
    if(j.has("rating"))Panel{Text("Agent review",style=MaterialTheme.typography.titleLarge);Text("★".repeat(j.obj("rating").optInt("stars").coerceIn(0,5)),color=Amber,fontSize=22.sp);Text(j.obj("rating").str("comment"))}
    Panel{
        Text("Activity history",style=MaterialTheme.typography.titleLarge)
        j.objects("history").reversed().forEach{h->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Column(Modifier.weight(1f)){Text(h.str("text"),fontWeight=FontWeight.Medium);Muted(h.str("by"))}
                Muted(displayDate(h.optLong("at")))
            }
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        }
    }
    if(s.role in listOf("admin","monitor"))Panel{
        Text("Monitoring notes",style=MaterialTheme.typography.titleLarge)
        val reviews=j.objects("reviews")
        if(reviews.isEmpty())Muted("No reviews recorded.")
        reviews.asReversed().forEach{r->
            Text(r.str("reason"),fontWeight=FontWeight.SemiBold);Text(r.str("note"));Muted(r.str("by")+" · "+displayDate(r.optLong("at")));Muted("Next review: "+r.str("followup"));HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable internal fun ActionDialog(spec:ActionSpec,s:FolioState,busy:Boolean,notice:String,vm:FolioViewModel,close:()->Unit,submit:(JSONObject,List<Uri>)->Unit){
    val j=s.jobs.firstOrNull{it.str("id")==spec.jobId} ?: JSONObject()
    val status=j.str("status")
    val agents=s.users.filter{it.str("role")=="agent"&&it.optBoolean("active",true)&&j.str("court") in it.list("courts")}
    var selection by remember(spec){mutableStateOf(when(spec.cmd){"assign"->agents.firstOrNull()?.str("id").orEmpty();"create_user"->"agent";"rate"->"5";"review"->"Court processing delay";else->""})}
    var text by remember(spec){mutableStateOf("")}
    var second by remember(spec){mutableStateOf("")}
    var third by remember(spec){mutableStateOf("")}
    var follow by remember(spec){mutableStateOf(LocalDate.now().plusDays(3).toString())}
    var confirm by remember(spec){mutableStateOf(false)}
    var error by remember(spec){mutableStateOf("")}
    var files by remember(spec){mutableStateOf(emptyList<Uri>())}
    var courts by remember(spec){mutableStateOf(setOf<String>())}
    fun handle(){
        try{
            val d=json("action" to spec.cmd)
            if(spec.jobId.isNotEmpty())d.put("id",spec.jobId)
            fun req(t:String,label:String):String=t.trim().also{require(it.isNotBlank()){ "Enter $label." }}
            when(spec.cmd){
                "assign"->d.put("agent",req(selection,"an eligible agent"))
                "create_user"->{d.put("role",selection);d.put("name",req(text,"name"));d.put("email",req(second,"email"));require("@" in second){"Enter a valid email."};require(third.length>=12){"Password must be at least 12 characters."};d.put("password",third);require(selection!="agent"||courts.isNotEmpty()){"Select court coverage."};d.put("courts",array(courts))}
                "add_court"->d.put("court",req(text,"court name"))
                "advance"->{if(status=="Prepared")d.put("ca",req(text,"official court CA number"));if(status=="Processing")require(j.objects("expenses").isNotEmpty()){"Record final expenses first."}}
                "expense"->{d.put("name",req(text,"expense description"));val amount=second.toDoubleOrNull();require(amount!=null&&amount.isFinite()&&amount in 0.0..1_000_000.0){"Enter a valid amount."};d.put("amount",amount)}
                "note","issue"->d.put("note",req(text,"details"))
                "payment"->d.put("reference",req(text,"payment reference"))
                "payment_check"->{d.put("accepted",spec.accept==true);if(spec.accept==true){require(confirm){"Confirm verification of actual payment."}}else d.put("reason",req(text,"reason"))}
                "dispatch"->d.put("tracking",req(text,"dispatch / collection reference"))
                "close"->require(confirm){"Confirm that all documents have been received."}
                "rate"->{d.put("rating",selection.toInt());d.put("comment",text.trim())}
                "review"->{d.put("reason",selection);d.put("note",req(text,"findings"));val date=runCatching{LocalDate.parse(follow)}.getOrNull();require(date!=null&&!date.isBefore(LocalDate.now())){"Enter next review date (YYYY-MM-DD), today or later."};d.put("followup",follow)}
            }
            error="";submit(d,files)
        }catch(e:Exception){error=e.message?:"Check the information."}
    }
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text(spec.title)},text={
        Column(Modifier.heightIn(max=470.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            when(spec.cmd){
                "assign"->if(agents.isEmpty()) Notice("No eligible agent. Create a staff account with this court assigned.",true) else Choice("Eligible agent",selection,agents.map{a->a.str("id") to (a.str("name")+" · "+s.jobs.count{it.str("agent")==a.str("id")&&it.str("status")!="Closed"}+" active")}){selection=it}
                "create_user"->{
                    Choice("Role",selection,listOf("agent" to "Court agent","monitor" to "Monitoring officer")){selection=it}
                    Field("Full name",text,{text=it});Field("Email address",second,{second=it},type=KeyboardType.Email);Field("Initial password (12+ characters)",third,{third=it},password=true)
                    if(selection=="agent"){Eyebrow("Agent court coverage");s.courts.forEach{c->Check(c,c in courts){checked->courts=if(checked)courts+c else courts-c}}}
                }
                "add_court"->Field("District | Court name",text,{text=it})
                "advance"->when(status){
                    "Prepared"->{Field("Official court CA number",text,{text=it});AttachmentPicker(files,{files=it},vm::notice,"Filing proof (optional)")}
                    "Processing"->{Notice("Final total: "+money(j.total())+". Expenses cannot be changed after readiness.");AttachmentPicker(files,{files=it},vm::notice,"Readiness proof (optional)")}
                    else->Text("Confirm this progress update.")
                }
                "expense"->{Field("Expense description",text,{text=it});Field("Amount (₹)",second,{second=it},type=KeyboardType.Decimal);AttachmentPicker(files,{files=it},vm::notice,"Receipt (optional)")}
                "note","issue"->Field("Details",text,{text=it},multi=true)
                "payment"->{Notice("Pay "+money(j.total())+" using payment instructions provided independently by Folio. This app does not transfer money.");Field("UTR / payment reference",text,{text=it})}
                "payment_check"->if(spec.accept==true){Text("Confirm that actual payment of "+money(j.total())+" has been received outside the app.");Check("I have verified actual receipt.",confirm){confirm=it}}else Field("Reason for rejection",text,{text=it},multi=true)
                "dispatch"->{Field(if(j.str("delivery")=="Postal")"Postal / courier tracking number" else "Collection location and instructions",text,{text=it});AttachmentPicker(files,{files=it},vm::notice,"Postal receipt (optional)")}
                "close"->{Text("Close only after receiving and checking every requested document.");Check("All copies received and checked.",confirm){confirm=it}}
                "rate"->{Choice("Rating",selection,(5 downTo 1).map{it.toString() to ("★".repeat(it)+" · "+listOf("Very poor","Poor","Average","Good","Excellent")[it-1])}){selection=it};Field("Feedback (optional)",text,{text=it},multi=true)}
                "review"->{Choice("Delay reason",selection,listOf("Court processing delay","Agent inactivity","Applicant information pending","Payment / delivery issue","Other").map{it to it}){selection=it};Field("Findings and recommended action",text,{text=it},multi=true);Field("Next review date (YYYY-MM-DD)",follow,{follow=it})}
            }
            if(error.isNotBlank())Notice(error,true)
            if(notice.isNotBlank()&&!busy)Notice(notice,true)
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    },confirmButton={Button(onClick={handle()},enabled=!busy&&(spec.cmd!="assign"||agents.isNotEmpty())){Text(if(busy)"Saving…" else "Confirm")}},dismissButton={TextButton(onClick=close,enabled=!busy){Text("Cancel")}})
}
