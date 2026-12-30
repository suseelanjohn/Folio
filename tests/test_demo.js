const fs=require('fs'),vm=require('vm'),assert=require('assert');
const storage=()=>{const a=new Map;return {getItem:k=>a.get(k)||null,setItem:(k,v)=>a.set(k,v),removeItem:k=>a.delete(k)}};
const app={innerHTML:''},toast={style:{}},modal={}; 
const context=vm.createContext({console,location:{protocol:'file:',search:''},localStorage:storage(),sessionStorage:storage(),document:{querySelector:s=>s==='#app'?app:s==='#toast'?toast:modal,addEventListener(){}},setTimeout,clearTimeout,Date,JSON,Number,Math,Array,Error,confirm:()=>true});
vm.runInContext(fs.readFileSync(require('path').join(__dirname,'../server/static/app.js'),'utf8'),context);
vm.runInContext(`
local=seed();state=scope('applicant');
localAction({action:'create',case:'Test 99',court:COURTS[0],docs:['Order'],copies:1,delivery:'Physical collection',address:'',notes:''});
const id=local.jobs[0].id;
state=scope('admin');localAction({action:'assign',id,agent:'agent'});
state=scope('agent');localAction({action:'advance',id});localAction({action:'advance',id,ca:'CA 99'});localAction({action:'advance',id});localAction({action:'expense',id,name:'Court fee',amount:100});localAction({action:'advance',id});
state=scope('applicant');localAction({action:'payment',id,reference:'TEST'});
state=scope('admin');localAction({action:'payment_check',id,accepted:true});
state=scope('agent');localAction({action:'dispatch',id,tracking:'POST'});
state=scope('applicant');localAction({action:'close',id});localAction({action:'rate',id,rating:5,comment:'Complete'});
page='detail';selected=id;render();if(!app.innerHTML.includes('Complete'))throw Error('Review not rendered');
state=scope('monitor');localAction({action:'review',id:local.jobs.find(overdue).id,reason:'Court delay',note:'Follow up',followup:'2027-01-04'});page='monitor';render();if(!app.innerHTML.includes('Mandatory 30+ day review'))throw Error('Monitoring missing');
`,context);
console.log('Offline demo logic and generated markup: PASS');
