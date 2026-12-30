package `in`.folio.documents

import org.junit.Assert.*
import org.junit.Test

class DemoEngineTest {
    @Test fun wholeWorkflow() {
        val db=DemoEngine()
        val s=db.apply("applicant",json("action" to "create","court" to initialCourts[0],"case" to "MCOP 99/2026","capacity" to "Counsel","docs" to array(listOf("Judgment / Award")),"copies" to 1,"delivery" to "Physical collection"))
        val id=s.jobs.first().str("id")
        fun act(role:String,cmd:String,vararg fields:Pair<String,Any?>)=db.apply(role,json("action" to cmd,"id" to id,*fields))
        assertEquals("Submitted",s.jobs.first().str("status"))
        assertThrows(IllegalArgumentException::class.java){act("monitor","assign","agent" to "agent")}
        act("admin","assign","agent" to "agent")
        act("agent","advance")
        act("agent","advance","ca" to "CA 99")
        act("agent","advance")
        assertThrows(IllegalArgumentException::class.java){act("agent","advance")}
        act("agent","expense","name" to "Court fee","amount" to 120.0)
        act("agent","advance")
        assertThrows(IllegalArgumentException::class.java){act("agent","dispatch","tracking" to "TRACK99")}
        act("applicant","payment","reference" to "REF123")
        act("admin","payment_check","accepted" to true)
        act("agent","dispatch","tracking" to "TRACK99")
        act("applicant","close")
        val closed=act("applicant","rate","rating" to 5,"comment" to "Excellent").jobs.first{it.str("id")==id}
        assertEquals("Closed",closed.str("status"))
        assertEquals(5,closed.obj("rating").optInt("stars"))
        assertEquals(120.0,closed.total(),0.01)
        assertFalse(closed.overdue())
    }

    @Test fun overdueAndAuthority() {
        val now=System.currentTimeMillis()
        val db=DemoEngine(DemoEngine.seed(now)){now}
        val late=db.scope("monitor").jobs.first{it.overdue(now)}
        assertEquals(34L,late.days(now))
        val review=db.apply("monitor",json("action" to "review","id" to late.str("id"),"reason" to "Court delay","note" to "Follow up","followup" to "2027-01-08"))
        assertEquals(1,review.jobs.first{it.str("id")==late.str("id")}.objects("reviews").size)
        assertFalse(db.scope("applicant").jobs.first{it.str("id")==late.str("id")}.has("reviews"))
        assertThrows(IllegalArgumentException::class.java){db.apply("agent",json("action" to "create_user","role" to "agent"))}
        val result=db.apply("admin",json("action" to "create_user","role" to "agent","name" to "Second Agent","email" to "second@example.local","password" to "samplePass12345","courts" to array(listOf(initialCourts[0]))))
        assertTrue(result.users.any{it.str("name")=="Second Agent"})
        assertTrue(db.scope("agent").jobs.all{it.str("agent")=="agent"})
    }
}
