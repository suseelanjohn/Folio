package `in`.folio.documents

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONObject

internal data class NavItem(val id:String,val label:String,val icon:String)
private fun navigation(role:String):List<NavItem> = buildList {
    add(NavItem("home","Overview","home"));add(NavItem("jobs",if(role=="agent")"My jobs" else "Requests","jobs"))
    when(role){"applicant"->add(NavItem("new","New request","plus"));"admin"->add(NavItem("team","Team","people"))}
    if(role=="admin"||role=="monitor")add(NavItem("monitor","Monitoring","clock"))
    add(NavItem("account","Account","user"))
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FolioApp(vm:FolioViewModel){
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar=remember{SnackbarHostState()}
    var config by rememberSaveable { mutableStateOf(false) }
    var modal by remember { mutableStateOf<ActionSpec?>(null) }
    val s=ui.session
    LaunchedEffect(ui.notice){if(ui.notice.isNotEmpty()){snackbar.showSnackbar(ui.notice);vm.notice("")}}
    BackHandler(enabled=s!=null&&ui.page!="home"&&!ui.busy){vm.navigate(if(ui.page=="detail")"jobs" else "home")}
    Scaffold(
        containerColor=MaterialTheme.colorScheme.background,
        snackbarHost={SnackbarHost(snackbar)},
        topBar={if(s!=null)Surface(color=MaterialTheme.colorScheme.background){
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=18.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Brand(compact=true);Spacer(Modifier.weight(1f))
                if(!ui.demo) IconButton(onClick={vm.refresh()},enabled=!ui.busy,modifier=Modifier.semantics { contentDescription="Refresh from server" }){FolioIcon("refresh")}
                Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=CircleShape){Box(Modifier.size(37.dp),contentAlignment=Alignment.Center){Text(s.me.str("name").take(2).uppercase(),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onPrimaryContainer)}}
            }
            }
        },
        bottomBar={if(s!=null){
            NavigationBar(containerColor=MaterialTheme.colorScheme.surface,tonalElevation=0.dp){
                navigation(s.role).forEach{n->
                    NavigationBarItem(selected=ui.page==n.id||(n.id=="jobs"&&ui.page=="detail")||(n.id=="team"&&ui.page=="courts"),
                        onClick={vm.navigate(n.id)},icon={FolioIcon(n.icon)},label={Text(n.label,maxLines=1,fontSize=10.sp)},alwaysShowLabel=true,
                        colors=NavigationBarItemDefaults.colors(indicatorColor=MaterialTheme.colorScheme.primaryContainer))
                }
            }
        }}
    ){pad->
        Box(Modifier.fillMaxSize().padding(pad)){
            if(s==null) AuthScreen(ui,vm){config=true}
            else key(ui.page,ui.detail) {
                Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal=18.dp,vertical=14.dp),
                    verticalArrangement=Arrangement.spacedBy(14.dp)){
                    if(ui.demo){
                        Surface(shape=RoundedCornerShape(9.dp),color=MaterialTheme.colorScheme.surfaceVariant){
                            Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                Muted("Offline demo · Sample records only",Modifier.weight(1f));TextButton(onClick={vm.logout()},enabled=!ui.busy){Text("Switch role",fontSize=12.sp)}
                            }
                        }
                    }
                    when(ui.page){
                        "home"->Dashboard(s,vm)
                        "jobs"->Requests(s,ui,vm,false)
                        "monitor"->Requests(s,ui,vm,true)
                        "new"->if(s.role=="applicant")NewRequest(s,vm,ui.busy)
                        "team"->if(s.role=="admin")Team(s,vm){modal=it}
                        "courts"->if(s.role=="admin")Courts(s){modal=it}
                        "detail"->s.jobs.firstOrNull{it.str("id")==ui.detail}?.let{JobDetail(s,it,vm,ui.busy){spec->modal=spec}}?:Notice("Request not available. Return to your requests.")
                        "account"->Account(s,ui,vm){config=true}
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if(ui.busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
        }
    }
    if(config)ConnectionDialog(ui.url,close={config=false},save={if(vm.config(it))config=false})
    modal?.let{spec->
        if(s!=null) ActionDialog(spec,s,ui.busy,ui.notice,vm,{if(!ui.busy)modal=null}){data,files->vm.submit(data,files){modal=null}}
    }
}
@Composable private fun ConnectionDialog(initial:String,close:()->Unit,save:(String)->Unit){
    var url by remember {mutableStateOf(initial)}
    AlertDialog(onDismissRequest=close,title={Text("Connect to Folio")},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Use your shared backend for real multi-device accounts. The offline demonstration needs no server.")
        Field("Server address",url,{url=it},type=KeyboardType.Uri)
        Muted("HTTPS required for release builds. Debug APK supports a trusted local Wi-Fi server using a private IP address.")
    }},confirmButton={TextButton(onClick={save(url)}){Text("Save address")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
@Composable private fun AuthScreen(ui:ScreenState,vm:FolioViewModel,configure:()->Unit){
    var mode by rememberSaveable {mutableStateOf("home")}
    var name by rememberSaveable {mutableStateOf("")}
    var email by rememberSaveable {mutableStateOf("")}
    var pass by remember {mutableStateOf("")}
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
        Spacer(Modifier.height(12.dp));Brand()
        Text("Documents, delivered\nwith distinction.",style=MaterialTheme.typography.headlineMedium)
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        if(mode=="demo"){
            PageTitle("Experience Folio","Choose a role to explore the shared sample workflow.")
            ui.demoUsers.forEach{u->Secondary(if(u.str("id") in roles)roleLabel(u.str("role")) else u.str("name")+" · "+roleLabel(u.str("role")),!ui.busy){vm.demo(u.str("id"))}}
            TextButton(onClick={mode="home"}){Text("Back")}
        }else{
            Panel {
                Text(if(mode=="register")"Create applicant account" else "Welcome back",style=MaterialTheme.typography.titleLarge)
                Muted(if(ui.url.isBlank())"Connect to your Folio server to sign in." else ui.url)
                if(mode=="register")Field("Full name",name,{name=it})
                Field("Email address",email,{email=it},type=KeyboardType.Email)
                Field("Password",pass,{pass=it},password=true)
                Primary(if(mode=="register")"Create account" else "Sign in",!ui.busy&&email.isNotBlank()&&pass.isNotBlank()&&(mode!="register"||name.isNotBlank())&&ui.url.isNotBlank()){vm.login(name,email,pass,mode=="register")}
                TextButton(onClick={mode=if(mode=="register")"home" else "register"}){Text(if(mode=="register")"Already registered? Sign in" else "New applicant? Register")}
                Muted("Agent and monitoring accounts are created by the administrator only.")
                Secondary("Server connection",!ui.busy,configure)
            }
            Primary("Explore offline demo",!ui.busy){mode="demo"}
            Muted("Independent document facilitation service. Not an official court portal.")
        }
    }
}
@Composable private fun Dashboard(s:FolioState,vm:FolioViewModel){
    val open=s.jobs.filter{it.str("status")!="Closed"}
    val overdue=open.count{it.overdue()}
    val awaiting=if(s.role=="admin")open.count{it.str("agent").isBlank()} else open.count{it.str("status") in listOf("Ready","Payment review")}
    Eyebrow(roleLabel(s.role));PageTitle("Overview","Welcome, "+s.me.str("name").substringBefore(" ")+".")
    Surface(color=Obsidian,shape=RoundedCornerShape(15.dp)){
        Column(Modifier.fillMaxWidth().padding(19.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    Text(when(s.role){"admin"->"Service, under control.";"agent"->"Your assigned work.";"monitor"->"Keep requests moving.";else->"Your documents. In capable hands."},style=MaterialTheme.typography.headlineMedium,color=Color.White)
                    Text(when(s.role){"admin"->"Allocate every request and verify payments.";"agent"->"Prepare, file and deliver documents.";"monitor"->"Review open applications older than 30 days.";else->"Request court copies and follow every step."},style=MaterialTheme.typography.bodySmall,color=Platinum)
                }
                DocumentMark(Modifier.width(54.dp).height(62.dp))
            }
            Button(onClick={when(s.role){"admin"->vm.navigate("jobs","Unassigned");"agent"->vm.navigate("jobs");"monitor"->vm.navigate("monitor");else->vm.navigate("new")}},colors=ButtonDefaults.buttonColors(containerColor=Porcelain,contentColor=Obsidian),shape=RoundedCornerShape(8.dp)){
                Text(when(s.role){"admin"->"Unassigned queue";"agent"->"View assigned jobs";"monitor"->"Review overdue";else->"+ New request"})
            }
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(7.dp),modifier=Modifier.fillMaxWidth()){
        Metric("OPEN REQUESTS",open.size,Modifier.weight(1f))
        Metric(if(s.role=="admin")"UNASSIGNED" else "PAYMENT STAGE",awaiting,Modifier.weight(1f))
        Metric("OVER 30 DAYS",overdue,Modifier.weight(1f),true)
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        Text("Recent applications",style=MaterialTheme.typography.titleLarge)
        TextButton(onClick={vm.navigate("jobs")}){Text("View all →")}
    }
    if(s.jobs.isEmpty())Notice("No applications yet.")
    s.jobs.take(6).forEach{JobCard(it,s){vm.detail(it.str("id"))}}
}
@Composable private fun Metric(label:String,n:Int,modifier:Modifier,error:Boolean=false){
    Surface(modifier=modifier,color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(11.dp),border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){
        Column(Modifier.padding(horizontal=10.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(label,fontSize=9.sp,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurfaceVariant,lineHeight=12.sp)
            Text(n.toString(),fontSize=29.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-1).sp,color=if(error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        }
    }
}
@Composable private fun JobCard(j:JSONObject,s:FolioState,open:()->Unit){
    Surface(onClick=open,color=MaterialTheme.colorScheme.surface,shape=MaterialTheme.shapes.medium,border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant),modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Eyebrow(j.str("id"));StatusChip(j.str("status"),j.overdue())}
            Text(j.str("case"),style=MaterialTheme.typography.titleMedium)
            Muted(j.str("court"));Muted(j.list("docs").joinToString(" · "))
            Spacer(Modifier.height(2.dp))
            LinearProgressIndicator(progress={((statuses.indexOf(j.str("status"))+1).coerceIn(0,10))/10f},modifier=Modifier.fillMaxWidth().height(3.dp),color=MaterialTheme.colorScheme.secondary,trackColor=MaterialTheme.colorScheme.surfaceVariant)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Muted("${j.days()} days"+if(j.overdue())" · Review required" else "");Muted(s.userName(j.str("agent"))+" →")}
        }
    }
}
@Composable private fun Requests(s:FolioState,ui:ScreenState,vm:FolioViewModel,monitor:Boolean){
    var query by rememberSaveable {mutableStateOf("")}
    val jobs=s.jobs.filter { j->
        val status=j.str("status")
        val matched=if(monitor)j.overdue() else when(ui.filter){"All"->true;"Open"->status!="Closed";"Unassigned"->j.str("agent").isBlank();"Payment"->status in listOf("Ready","Payment review");"Overdue"->j.overdue();else->status==ui.filter}
        matched&&listOf(j.str("case"),j.str("id"),j.str("ca"),j.str("court"),j.list("docs").joinToString()).joinToString(" ").contains(query,ignoreCase=true)
    }
    PageTitle(if(monitor)"Monitoring" else "Applications",if(monitor)"Mandatory 30+ day review" else "Track your document requests")
    if(monitor)Notice("Every application still open beyond 30 days requires monitoring review.",true)
    else LazyRow(horizontalArrangement=Arrangement.spacedBy(7.dp)){items(listOf("All","Open","Unassigned","Payment","Overdue","Closed")){f->FilterChip(selected=ui.filter==f,onClick={vm.filter(f)},label={Text(f)})}}
    Field("Search case, CA or court",query,{query=it})
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){Text("${jobs.size} applications",style=MaterialTheme.typography.titleLarge);if(s.role=="applicant")TextButton(onClick={vm.navigate("new")}){Text("+ New")}}
    if(jobs.isEmpty())Notice("No matching applications.")
    jobs.forEach{JobCard(it,s){vm.detail(it.str("id"))}}
}
@Composable private fun NewRequest(s:FolioState,vm:FolioViewModel,busy:Boolean){
    var court by rememberSaveable{mutableStateOf(s.courts.firstOrNull().orEmpty())}
    var case by rememberSaveable{mutableStateOf("")};var cause by rememberSaveable{mutableStateOf("")}
    var capacity by rememberSaveable{mutableStateOf("Counsel")};var docs by remember{mutableStateOf(setOf<String>())}
    var copies by rememberSaveable{mutableStateOf("1")};var notes by rememberSaveable{mutableStateOf("")}
    var delivery by rememberSaveable{mutableStateOf("Postal")};var address by rememberSaveable{mutableStateOf("")}
    var files by remember {mutableStateOf(emptyList<Uri>())};var entitled by rememberSaveable{mutableStateOf(false)}
    PageTitle("New request","Tell us which court documents you need.")
    Panel{
        Eyebrow("Court & case details")
        Choice("Court",court,s.courts.map{it to it}){court=it}
        Field("Case type / number / year",case,{case=it});Field("Cause title (optional)",cause,{cause=it})
        Choice("Applicant capacity",capacity,listOf("Party","Counsel","Authorised representative","Third party (permission required)").map{it to it}){capacity=it}
    }
    Panel{
        Eyebrow("Required documents")
        documentTypes.forEach{d->Check(d,d in docs){checked->docs=if(checked)docs+d else docs-d}}
        Field("Number of sets",copies,{copies=it},type=KeyboardType.Number);Field("Additional document details",notes,{notes=it},multi=true)
        AttachmentPicker(files,{files=it},vm::notice,"Supporting documents (optional)")
    }
    Panel{
        Eyebrow("Delivery preferences")
        Choice("Delivery",delivery,listOf("Postal","Physical collection").map{it to it}){delivery=it}
        if(delivery=="Postal")Field("Postal address",address,{address=it},multi=true)
        Notice("Final expenses will be itemised after copies are ready. No payment is collected now.")
        Check("I confirm I am entitled to request these court records.",entitled){entitled=it}
    }
    val count=copies.toIntOrNull() ?: 0
    Primary("Submit application →",!busy&&court.isNotBlank()&&case.isNotBlank()&&docs.isNotEmpty()&&count in 1..20&&entitled&&(delivery!="Postal"||address.isNotBlank())){
        vm.submit(json("action" to "create","court" to court,"case" to case,"cause" to cause,"capacity" to capacity,"docs" to array(docs),"copies" to count,"delivery" to delivery,"address" to address,"notes" to notes),files)
    }
}
@Composable private fun Team(s:FolioState,vm:FolioViewModel,action:(ActionSpec)->Unit){
    PageTitle("Team","Only the administrator creates and allocates agents.")
    Primary("+ Create staff"){action(ActionSpec("create_user","Create staff account"))}
    Secondary("Manage court directory"){vm.navigate("courts")}
    s.users.filter{it.str("role") in listOf("agent","monitor")}.forEach{u->
        val jobs=s.jobs.filter{it.str("agent")==u.str("id")};val ratings=jobs.filter{it.has("rating")}
        Panel{
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer){Box(Modifier.size(42.dp),contentAlignment=Alignment.Center){Text(u.str("name").take(2).uppercase())}}
                Column{Text(u.str("name"),style=MaterialTheme.typography.titleMedium);Muted(roleLabel(u.str("role"))+" · "+u.str("email"))}
            }
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
            Muted(u.list("courts").joinToString(" · ").ifBlank{"Monitoring access"})
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Muted("${jobs.count{it.str("status")!="Closed"}} active · ${jobs.count{it.str("status")=="Closed"}} closed")
                Muted(if(ratings.isEmpty())"No ratings" else "★ %.1f".format(ratings.map{it.obj("rating").optInt("stars")}.average()))
            }
        }
    }
}
@Composable private fun Courts(s:FolioState,action:(ActionSpec)->Unit){
    PageTitle("Courts","Pilot court list · Verify local court names and procedure.")
    Primary("+ Add court"){action(ActionSpec("add_court","Add court"))}
    s.courts.forEach{c->Panel{Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){FolioIcon("courts");Text(c)}}}
}
@Composable private fun Account(s:FolioState,ui:ScreenState,vm:FolioViewModel,configure:()->Unit){
    var reset by remember{mutableStateOf(false)}
    PageTitle("Account")
    Panel{
        Text(s.me.str("name"),style=MaterialTheme.typography.titleLarge);Muted(roleLabel(s.role));Muted(s.me.str("email"))
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
        if(ui.demo){
            Primary("Switch demo role",!ui.busy){vm.logout()}
            Secondary("Reset sample data",!ui.busy){reset=true}
        }else{
            Muted("Server: "+ui.url)
            Secondary("Refresh data",!ui.busy){vm.refresh()}
            Primary("Sign out",!ui.busy){vm.logout()}
        }
        Muted("Folio 2.0 · Premium Document Services")
        Muted("Independent document facilitation. Not an official court portal.")
    }
    if(reset)AlertDialog(onDismissRequest={reset=false},title={Text("Reset sample data?")},text={Text("This deletes all offline demo changes.")},confirmButton={TextButton(onClick={reset=false;vm.resetDemo()}){Text("Reset")}},dismissButton={TextButton(onClick={reset=false}){Text("Cancel")}})
}
