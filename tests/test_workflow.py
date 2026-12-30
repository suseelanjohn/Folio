"""Run with python3 -m unittest discover -s tests -v from Folio-1.0."""
import importlib.util, tempfile, unittest, time, json
from pathlib import Path
spec=importlib.util.spec_from_file_location('folio',Path(__file__).parents[1]/'server/folio.py')
f=importlib.util.module_from_spec(spec);spec.loader.exec_module(f)
class Workflow(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory(); f.DB=Path(self.temp.name)/'test.sqlite3'; f.start('secure-test-password-123')
        with f.conn() as c: self.s=f.load(c)
        self.ad=self.s['users'][0]; self.ap=f.new_user(self.s,dict(name='Applicant',email='a@test.local',password='password12345'),'applicant')
        f.action(self.s,self.ad,dict(action='create_user',role='agent',name='Agent',email='agent@test.local',password='password12345',courts=[self.s['courts'][0]]))
        f.action(self.s,self.ad,dict(action='create_user',role='monitor',name='Monitor',email='monitor@test.local',password='password12345'))
        self.ag=self.s['users'][2]; self.mo=self.s['users'][3]
        f.action(self.s,self.ap,dict(action='create',court=self.s['courts'][0],case='MCOP 42/2026',cause='',capacity='Counsel',docs=['Judgment'],copies=1,delivery='Postal',address='Example',notes=''))
        self.j=self.s['jobs'][0]
    def a(self,u,cmd,**kw): f.action(self.s,u,dict(action=cmd,id=self.j['id'],**kw))
    def test_complete(self):
        self.a(self.ad,'assign',agent=self.ag['id'])
        self.a(self.ag,'advance'); self.a(self.ag,'advance',ca='CA 100')
        self.a(self.ag,'advance'); self.a(self.ag,'expense',name='Court fee',amount=120)
        self.a(self.ag,'advance'); self.assertEqual(self.j['status'],'Ready')
        self.a(self.ap,'payment',reference='TESTUTR')
        self.a(self.ad,'payment_check',accepted=True)
        self.a(self.ag,'dispatch',tracking='TESTPOST')
        self.a(self.ap,'close'); self.a(self.ap,'rate',rating=5,comment='Complete')
        self.assertEqual(self.j['status'],'Closed');self.assertEqual(self.j['rating']['stars'],5)
    def test_permission_and_age(self):
        for user in (self.ap,self.ag,self.mo):
            with self.assertRaises(ValueError): self.a(user,'assign',agent=self.ag['id'])
        with self.assertRaises(ValueError): f.action(self.s,self.mo,dict(action='create_user',role='agent'))
        with self.assertRaises(ValueError): self.a(self.ap,'payment',reference='TEST')
        self.assertEqual(len(f.scope(self.s,self.ag)['jobs']),0)
        self.j['created']-=31*86400000
        self.assertTrue(f.overdue(self.j)); self.a(self.mo,'review',reason='Court delay',note='Follow up',followup='2027-01-02')
        self.assertNotIn('reviews',f.scope(self.s,self.ap)['jobs'][0])
        self.assertIn('reviews',f.scope(self.s,self.mo)['jobs'][0])
    def tearDown(self): self.temp.cleanup()
if __name__=='__main__': unittest.main()
