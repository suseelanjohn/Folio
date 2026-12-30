package `in`.folio.documents

import org.json.JSONObject
import java.util.UUID
import java.time.LocalDate

/** Sample-only offline workflow. Real permissions are enforced by the server. */
internal class DemoEngine(var db:JSONObject = seed(), private val clock:()->Long = System::currentTimeMillis) {
    companion object {
        fun seed(now:Long=System.currentTimeMillis()):JSONObject {
            fun user(id:String,name:String,role:String) = json("id" to id,"name" to name,"role" to role,"email" to "$id@demo.local","active" to true,"courts" to array(if(role=="agent")initialCourts else emptyList<String>()))
            fun job(id:String,case:String,status:String,days:Int,agent:String?,court:String,docs:List<String>,expenses:List<JSONObject>) = json(
                "id" to id,"case" to case,"status" to status,"owner" to "applicant","agent" to agent,"court" to court,
                "cause" to "Illustrative case","capacity" to "Counsel","docs" to array(docs),"copies" to 1,"delivery" to "Postal","address" to "Sample address",
                "notes" to "","created" to (now-days*86_400_000L),"ca" to if(agent==null) "" else "CA 192/2026",
                "expenses" to array(expenses),"reviews" to array(emptyList<JSONObject>()),"attachments" to array(emptyList<JSONObject>()),
                "history" to array(listOf(json("at" to (now-days*86_400_000L),"by" to "Sample applicant","text" to "Request submitted"),json("at" to now,"by" to "Folio","text" to status))))
            return json("seq" to 3,"courts" to array(initialCourts),"users" to array(listOf(user("applicant","Sample Applicant","applicant"),user("admin","Folio Administrator","admin"),user("agent","Arun Kumar","agent"),user("monitor","Monitoring Officer","monitor"))),
                "jobs" to array(listOf(
                    job("FL-2026-00003","O.S. 142/2025","Submitted",1,null,initialCourts[1],listOf("Order"),emptyList()),
                    job("FL-2026-00002","M.C.O.P. 328/2024","Processing",34,"agent",initialCourts[0],listOf("Judgment / Award","Deposition"),listOf(json("name" to "Court copy fee","amount" to 120))),
                    job("FL-2026-00001","M.C.O.P. 211/2025","Ready",9,"agent",initialCourts[0],listOf("Judgment / Award"),listOf(json("name" to "Court copy fee","amount" to 120),json("name" to "Agent service charge","amount" to 200),json("name" to "Postal charge","amount" to 60)))
                )))
        }
    }
    fun users()=db.objects("users")
    fun scope(uid:String):FolioState {
        val me=users().first{it.str("id")==uid}
        val role=me.str("role")
        val jobs=db.objects("jobs").filter{when(role){"applicant"->it.str("owner")==uid;"agent"->it.str("agent")==uid;else->true}}.map {
            it.copyJson().apply { if(role in listOf("applicant","agent")) remove("reviews") }
        }
        val visible=if(role=="admin")users() else users().filter{u->u.str("id")==uid||jobs.any{it.str("agent")==u.str("id")||it.str("owner")==u.str("id")}}
        return FolioState(json("me" to me.copyJson(),"users" to array(visible.map{it.copyJson()}),"courts" to array(db.list("courts")),"jobs" to array(jobs)))
    }
    fun apply(uid:String,d:JSONObject):FolioState {
        val before=db.copyJson()
        try {
            val u=users().first{it.str("id")==uid}
            val role=u.str("role")
            val cmd=d.str("action")
            fun need(ok:Boolean,message:String="Action not permitted.") { require(ok){message} }
            fun required(k:String):String=d.str(k).trim().also{need(it.isNotBlank(),"Enter $k.")}
            when(cmd){
                "create_user"->{
                    need(role=="admin","Admin only.")
                    val r=required("role");need(r in listOf("agent","monitor"))
                    val email=required("email").lowercase();need("@" in email && users().none{it.str("email")==email},"Enter a unique valid email.")
                    need(d.str("password").length>=12,"Password must be 12+ characters.")
                    val courts=d.list("courts");need(r!="agent" || (courts.isNotEmpty()&&courts.all{it in db.list("courts")}),"Select eligible courts.")
                    db.arr("users").put(json("id" to UUID.randomUUID().toString(),"name" to required("name"),"email" to email,"role" to r,"active" to true,"courts" to array(courts)))
                }
                "add_court"-> { need(role=="admin"); val c=required("court");need(c !in db.list("courts"),"Court already exists.");db.arr("courts").put(c) }
                "create"-> {
                    need(role=="applicant");val c=required("court");need(c in db.list("courts"),"Select a court.")
                    val docs=d.list("docs");need(docs.isNotEmpty(),"Select at least one document.")
                    val copies=d.optInt("copies");need(copies in 1..20,"Copies must be 1–20.")
                    val delivery=required("delivery");need(delivery in listOf("Postal","Physical collection"))
                    if(delivery=="Postal") required("address")
                    val seq=db.optInt("seq")+1;db.put("seq",seq)
                    val j=d.copyJson().apply{
                        remove("action");put("id","FL-${LocalDate.now().year}-${seq.toString().padStart(5,'0')}")
                        put("status","Submitted");put("owner",uid);put("agent",JSONObject.NULL);put("created",clock());put("ca","");put("expenses",array(emptyList<JSONObject>()));put("reviews",array(emptyList<JSONObject>()));put("history",array(listOf(json("at" to clock(),"by" to u.str("name"),"text" to "Request submitted"))))
                    }
                    required("case");required("capacity")
                    db.put("jobs",array(listOf(j)+db.objects("jobs")))
                }
                else->{
                    val j=db.objects("jobs").firstOrNull{it.str("id")==d.str("id")} ?: error("Request not found.")
                    val st=j.str("status");val agent=role=="agent"&&j.str("agent")==uid;val owner=role=="applicant"&&j.str("owner")==uid
                    need(agent||owner||role in listOf("admin","monitor"))
                    fun event(t:String){j.arr("history").put(json("at" to clock(),"by" to u.str("name"),"text" to t))}
                    fun status(s:String){j.put("status",s);event(s)}
                    when(cmd){
                        "assign"->{need(role=="admin"&&st !in listOf("Closed","Dispatched"));val a=users().firstOrNull{it.str("id")==d.str("agent")&&it.str("role")=="agent"&&j.str("court") in it.list("courts")&&it.optBoolean("active")}?:error("Select eligible agent.");j.put("agent",a.str("id"));if(st=="Submitted")j.put("status","Assigned");event("Allocated to "+a.str("name"))}
                        "advance"->{need(agent);val n=mapOf("Assigned" to "Prepared","Prepared" to "Filed","Filed" to "Processing","Processing" to "Ready")[st]?:error("Invalid stage.");if(n=="Filed"){j.put("ca",required("ca"));j.put("filingProof",d.arr("attachments"))};if(n=="Ready"){need(j.objects("expenses").isNotEmpty(),"Record final expenses first.");j.put("readyProof",d.arr("attachments"));j.put("readyAt",clock())};status(n)}
                        "expense"->{need(agent&&st in listOf("Assigned","Prepared","Filed","Processing"));val a=d.optDouble("amount");need(a.isFinite()&&a in 0.0..1_000_000.0,"Invalid amount.");j.arr("expenses").put(json("name" to required("name"),"amount" to a,"proof" to d.arr("attachments"),"at" to clock()));event("Expense recorded")}
                        "note"->{need((agent||role=="admin")&&st!="Closed");event(required("note"))}
                        "payment"->{need(owner&&st=="Ready");j.put("paymentRef",required("reference"));status("Payment review")}
                        "payment_check"->{need(role=="admin"&&st=="Payment review");if(d.optBoolean("accepted")){j.put("status","Paid");event("Payment manually verified")}else{j.put("status","Ready");event("Payment reference rejected: "+required("reason"))}}
                        "dispatch"->{need(agent&&st=="Paid");j.put("tracking",required("tracking"));j.put("dispatchProof",d.arr("attachments"));status("Dispatched")}
                        "close"->{need(owner&&st=="Dispatched");j.put("closedAt",clock());status("Closed")}
                        "rate"->{need(owner&&st=="Closed"&&!j.has("rating"));val stars=d.optInt("rating");need(stars in 1..5);j.put("rating",json("stars" to stars,"comment" to d.str("comment")));event("Applicant submitted review")}
                        "review"->{need(role in listOf("monitor","admin")&&j.overdue(clock()));j.arr("reviews").put(json("at" to clock(),"by" to u.str("name"),"reason" to required("reason"),"note" to required("note"),"followup" to required("followup")));event("Monitoring review recorded")}
                        "issue"->{need(owner&&st!="Closed");event("Applicant issue: "+required("note"))}
                        else->error("Unknown action.")
                    }
                }
            }
            return scope(uid)
        } catch(e:Exception){db=before;throw e}
    }
}
