/* No external packages required. Executes the actual app JS in a minimal DOM stub.
   This validates data logic and form handlers, not Android alarms or visual rendering. */
const fs=require('node:fs'), vm=require('node:vm'), assert=require('node:assert/strict'), path=require('node:path');
const els=new Map(),storage=new Map();
function el(id){if(!els.has(id))els.set(id,{id,innerHTML:'',textContent:'',value:'',hidden:false,style:{},listeners:{},addEventListener(n,cb){this.listeners[n]=cb},scrollIntoView(){},click(){},setAttribute(){},classList:{add(){},remove(){}}});return els.get(id)}
const document={getElementById:el,querySelector:()=>el('modal'),addEventListener(){},body:el('body'),createElement:()=>el('new')};
const ctx=vm.createContext({console,document,window:{scrollTo(){},open(){}},localStorage:{getItem:k=>storage.get(k)||null,setItem:(k,v)=>storage.set(k,v)},setInterval:()=>0,setTimeout:()=>0,clearTimeout(){},URL,Blob});
const html=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/index.html'),'utf8');
vm.runInContext(html.match(/<script>([\s\S]*?)<\/script>/)[1],ctx);
const run=code=>vm.runInContext(code,ctx);
function obj(code){return JSON.parse(run('JSON.stringify('+code+')'))}
const day=run('localDay(new Date(Date.now()+86400000))');
assert.equal(run('phoneNormalize("(11) 99999-4433")'),'5511999994433');
assert.equal(run('phoneNormalize("+351 912345678")'),'351912345678');
assert.equal(run('phoneValid("123")'),false);
assert.throws(()=>run('clean({version:0})'));
assert.match(el('main').innerHTML,/Nenhum horário marcado/);
run('handle("new")');el('clientSelect').value='';el('newName').value='Maria Aparecida';el('newPhone').value='(11) 99999-4433';
el('bookDate').value=day;el('bookTime').value='10:00';el('service').value='Depilação';el('note').value='';el('bookingForm').listeners.submit({preventDefault(){}});
assert.equal(run('data.clients.length'),1);assert.equal(run('data.appointments.length'),1);
const c=obj('data.clients[0]'),a=obj('data.appointments[0]');
assert.equal(c.phone,'5511999994433');assert.match(el('main').innerHTML,/Maria Aparecida/);
run('handle("next")');assert.match(el('overlay').innerHTML,/Maria Aparecida/);assert.match(run('remaining(nextBooking())'),/h|d|min/);
run('handle("new")');el('clientSelect').value=c.id;el('bookDate').value=day;el('bookTime').value='10:00';
el('bookingForm').listeners.submit({preventDefault(){}});assert.match(el('formError').textContent,/Já existe/);assert.equal(run('data.appointments.length'),1);
el('bookTime').value='11:00';el('service').value='Terapia';el('bookingForm').listeners.submit({preventDefault(){}});
assert.equal(run('data.clients.length'),1);assert.equal(run('data.appointments.length'),2);
run('handle("agenda")');
assert.equal(el('regularBrand').hidden,true);
assert.equal(el('agendaHeading').hidden,false);
assert.match(el('agendaHeadingIcon').innerHTML,/<svg/);
assert.doesNotMatch(el('main').innerHTML,/Minha Agenda|Minha agenda|Toque em um dia/);
assert.equal(el('topHeader').className,'top agenda-top');
run('handle("day:'+day+'")');assert.match(el('main').innerHTML,/10:00/);
run('handle("detail:'+a.id+'")');assert.match(el('overlay').innerHTML,/Lembrar cliente pelo WhatsApp/);
run('handle("edit:'+a.id+'")');el('clientSelect').value=c.id;el('bookDate').value=day;el('bookTime').value='09:45';el('bookingForm').listeners.submit({preventDefault(){}});
assert.equal(run('getBooking("'+a.id+'").time'),'09:45');
assert.match(el('main').innerHTML,new RegExp('data-act="cancel:'+a.id+'"'));
run('handle("cancel:'+a.id+'")');assert.match(el('overlay').innerHTML,/Maria Aparecida/);assert.match(el('overlay').innerHTML,/09:45/);
run('handle("confirm-cancel:'+a.id+'")');assert.equal(run('getBooking("'+a.id+'").status'),'cancelled');assert.equal(run('nextBooking().time'),'11:00');
// A cancelled card moves below scheduled bookings and can be reactivated in place.
assert.ok(el('main').innerHTML.indexOf('detail:'+a.id)>el('main').innerHTML.indexOf('11:00'));
assert.match(run('bookingCard(getBooking("'+a.id+'"))'),/class="cancelled-card"/);
assert.match(el('main').innerHTML,new RegExp('data-act="reschedule:'+a.id+'"'));
run('handle("reschedule:'+a.id+'")');
assert.match(el('overlay').innerHTML,/Remarcar atendimento/);
assert.match(el('overlay').innerHTML,/Confirmar novo horário/);
el('clientSelect').value=c.id;el('bookDate').value='2000-01-01';el('bookTime').value='08:00';
el('service').value='Depilação';el('note').value='Observação preservada';
el('bookingForm').listeners.submit({preventDefault(){}});
assert.match(el('formError').textContent,/horário futuros/);
assert.equal(run('getBooking("'+a.id+'").status'),'cancelled');
el('bookDate').value=day;el('bookTime').value='11:00';
el('bookingForm').listeners.submit({preventDefault(){}});
assert.match(el('formError').textContent,/Já existe/);
assert.equal(run('getBooking("'+a.id+'").status'),'cancelled');
el('bookTime').value='12:00';el('bookingForm').listeners.submit({preventDefault(){}});
assert.equal(run('data.appointments.length'),2);
assert.equal(run('data.clients.length'),1);
assert.equal(run('getBooking("'+a.id+'").status'),'scheduled');
assert.equal(run('getBooking("'+a.id+'").clientId'),c.id);
assert.equal(run('getBooking("'+a.id+'").time'),'12:00');
assert.equal(run('getBooking("'+a.id+'").service'),'Depilação');
assert.equal(run('getBooking("'+a.id+'").note'),'Observação preservada');
assert.doesNotMatch(run('bookingCard(getBooking("'+a.id+'"))'),/cancelled-card|reschedule:/);
assert.match(run('bookingCard(getBooking("'+a.id+'"))'),/cancel:/);
assert.equal(run('nextBooking().time'),'11:00');
run('handle("clients")');
assert.equal(el('regularBrand').hidden,false);
assert.equal(el('agendaHeading').hidden,true);
assert.match(el('main').innerHTML,/screenhead centered/);
run('handle("editClient:'+c.id+'")');el('cname').value='Maria A.';el('cphone').value='(11) 99999-4433';el('clientForm').listeners.submit({preventDefault(){}});
assert.equal(run('client("'+c.id+'").name'),'Maria A.');
run('handle("settings")');el('lead').listeners.change({target:{value:'30'}});assert.equal(run('data.lead'),30);
assert.equal(JSON.parse(storage.get('minha-agenda-v1')).lead,30);
run('window.importBackupText(JSON.stringify({version:0}))');assert.match(el('feedback').innerHTML,/Arquivo inválido/);
run('window.importBackupText(JSON.stringify({version:1,clients:[],appointments:[],lead:10}))');el('confirmImport').listeners.click();assert.equal(run('data.clients.length'),0);
run('handle("confirm-demo")');assert.equal(run('data.appointments.length'),3);
assert.equal(run('data.clients.length'),3);
// Simulate the clock passing subsequent appointments. Cancelled bookings must
// not cause automatic completion; the most recently started one stays open.
const fixture=run(`(()=>{
 const clientId="auto-client";
 return {version:1,lead:10,clients:[{id:clientId,name:"Cliente teste",phone:""}],appointments:[
 {id:"a-first",clientId,date:"2025-11-10",time:"09:00",service:"Depilação",note:"",status:"scheduled"},
 {id:"a-cancelled",clientId,date:"2025-11-10",time:"10:00",service:"Depilação",note:"",status:"cancelled"},
 {id:"a-next",clientId,date:"2025-11-10",time:"11:00",service:"Depilação",note:"",status:"scheduled"},
 {id:"a-future",clientId,date:"2099-11-10",time:"11:00",service:"Depilação",note:"",status:"scheduled"}
 ]};
})()`);
ctx.fixture=fixture;
assert.equal(run('applyAutoCompletion(fixture,new Date("2025-11-10T10:00:00").getTime())'),false);
assert.equal(run('fixture.appointments[0].status'),'scheduled');
assert.equal(run('applyAutoCompletion(fixture,new Date("2025-11-10T11:00:00").getTime())'),true);
assert.equal(run('fixture.appointments[0].status'),'done');
assert.equal(run('fixture.appointments[0].autoCompleted'),true);
assert.equal(run('fixture.appointments[1].status'),'cancelled');
assert.equal(run('fixture.appointments[2].status'),'scheduled');
assert.equal(run('fixture.appointments[3].status'),'scheduled');
assert.equal(run('clean(fixture).appointments[0].autoCompleted'),true);
// Loading/updating old data automatically catches up and persists results.
run('fixture.appointments[0].status="scheduled";delete fixture.appointments[0].autoCompleted;data=clean(fixture);lastAutoMinute=-1;tick()');
assert.equal(run('getBooking("a-first").status'),'done');
assert.equal(JSON.parse(storage.get('minha-agenda-v1')).appointments[0].autoCompleted,true);
assert.equal(run('getBooking("a-next").status'),'scheduled');
assert.match(run('bookingCard(getBooking("a-first"))'),/Atendida/);
assert.doesNotMatch(run('bookingCard(getBooking("a-first"))'),/cancel:a-first/);
assert.match(run('bookingCard(getBooking("a-first"))'),/class="completed-card"/);
assert.match(run('bookingCard(getBooking("a-first"))'),/aria-label="Atendimento concluído"/);
assert.match(run('bookingCard(getBooking("a-first"))'),/m5 12 4 4L19 6/);
assert.match(run('bookingCard(getBooking("a-next"))'),/cancel:a-next/);
assert.doesNotMatch(run('bookingCard(getBooking("a-next"))'),/completed-card/);
assert.match(run('bookingCard({...getBooking("a-next"),status:"done",autoCompleted:false})'),/completed-card/);
assert.doesNotMatch(run('bookingCard(getBooking("a-cancelled"))'),/completed-card|data-act="cancel:a-cancelled"/);
assert.match(run('bookingCard(getBooking("a-cancelled"))'),/class="cancelled-card"/);
assert.match(run('bookingCard(getBooking("a-cancelled"))'),/reschedule:a-cancelled/);
assert.deepEqual(obj('byDay("2025-11-10").map(a=>a.id)'),['a-next','a-first','a-cancelled']);
assert.match(html,/\.completed-card\{width:56px;height:56px;[^}]*border-radius:50%/);
assert.match(html,/\.cancel-card\{width:56px;height:56px;/);
run('detail(getBooking("a-first"))');
assert.match(el('overlay').innerHTML,/automaticamente/);
assert.match(el('overlay').innerHTML,/cancel:a-first/); // correction remains available in details
run('handle("cancel:a-first");handle("confirm-cancel:a-first")');
assert.equal(run('getBooking("a-first").status'),'cancelled');
assert.equal(run('getBooking("a-first").autoCompleted'),undefined);
assert.doesNotMatch(run('bookingCard(getBooking("a-first"))'),/data-act="cancel:a-first"|completed-card/);
assert.match(run('bookingCard(getBooking("a-first"))'),/cancelled-card/);
assert.match(run('bookingCard(getBooking("a-first"))'),/reschedule:a-first/);
assert.match(html,/\.cancelled-card\{width:56px;height:56px;[^}]*border-radius:50%/);
assert.match(html,/btn\("Novo agendamento","new","plus","secondary full"\)/);
assert.match(html,/btn\("Agendar pelo WhatsApp","waImport","whatsapp","primary full"\)/);
assert.match(html,/btn\("Quanto tempo tenho\?","next","clock","gold full"\)/);
console.log('PASS — ordenação por situação, X vermelho, remarcação no mesmo registro, conflitos e cores dos atalhos.');
assert.match(html,/prefers-reduced-motion/);
assert.match(html,/sheetOut/);
console.log('PASS — conclusão automática, indicador verde, cancelamento direto de agendadas, correção no detalhe, cabeçalhos e transições.');
console.log('PASS — cadastro, telefone, conflito, reutilização, calendário, contador, alteração, cancelamento, edição, antecedência, persistência, restauração e exemplos.');

// Keyboard viewport regression: exercise the actual focus/scroll code with
// simulated layout rectangles (Android's system insets require device testing).
const sheet={scrollTop:0,getBoundingClientRect:()=>({top:0,bottom:360})};
const focused={matches:()=>true,closest:selector=>selector===".modal"?sheet:null,getBoundingClientRect:()=>({top:350,bottom:402})};
document.activeElement=focused;
run('keepAgendaFieldVisible()');
assert.equal(sheet.scrollTop,54);
focused.getBoundingClientRect=()=>({top:5,bottom:57});
run('keepAgendaFieldVisible()');
assert.equal(sheet.scrollTop,47);
focused.getBoundingClientRect=()=>({top:40,bottom:92});
run('keepAgendaFieldVisible()');
assert.equal(sheet.scrollTop,47);
const viewportCSS={};
document.documentElement={style:{setProperty(k,v){viewportCSS[k]=v}}};
ctx.window.visualViewport={height:360,offsetTop:10};
run('updateAgendaViewport()');
assert.equal(viewportCSS['--agenda-visible-height'],'360px');
assert.equal(viewportCSS['--agenda-visible-top'],'10px');
ctx.window.visualViewport={height:844,offsetTop:0};
run('updateAgendaViewport()');
assert.equal(viewportCSS['--agenda-visible-height'],'844px');
assert.equal(viewportCSS['--agenda-visible-top'],'0px');
assert.match(html,/\.modal-overlay\{top:var\(--agenda-visible-top\)/);
console.log('PASS — rolagem do campo focado e ajuste da área visível ao abrir/fechar o teclado.');

// Import is a draft: no records are added until the normal form is submitted.
const beforeImport=run('JSON.stringify(data)');
run('window.importWhatsAppContact("Cliente Teste","+5519900000000")');
assert.equal(el('newName').value,'Cliente Teste');
assert.equal(el('newPhone').value,'+5519900000000');
assert.equal(run('JSON.stringify(data)'),beforeImport);
run('window.importWhatsAppContact("","123")');
assert.equal(el('newName').value,'');
assert.equal(el('newPhone').value,'');
assert.equal(run('JSON.stringify(data)'),beforeImport);
console.log('PASS — importação preenche somente rascunho; falha deixa campos livres.');
