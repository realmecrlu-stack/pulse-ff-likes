(() => {
"use strict";
const $=id=>document.getElementById(id);
const csrf=document.querySelector('meta[name="csrf-token"]').content;
const uid=$("uid"), quantity=$("quantity"),send=$("send"),res=$("result"),approved=$("approved");
let ready=false;
const mode=()=>document.querySelector('input[name="mode"]:checked').value;
const valid=()=>ready && /^[0-9]{6,15}$/.test(uid.value.trim()) && [100,200].includes(+quantity.value) && (mode()==="today" || approved.checked);
function refresh(){
 $("dailyInfo").classList.toggle("hidden",mode()!=="daily");
 $("showUid").textContent=uid.value.trim()||"Nenhum";
 $("showCount").textContent=quantity.value||"—";
 $("showMode").textContent=mode()==="today"?"Só hoje":"Diariamente";
 send.disabled=!valid();
}
function result(message,error=false){
 res.textContent=message;res.className="status "+(error?"error":"warn");
}
async function jsonpost(url,value){
 const r=await fetch(url,{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:JSON.stringify(value)});
 const d=await r.json();if(!r.ok)throw new Error(d.error||d.message||"Falha ao enviar");return d;
}
[uid,quantity,approved,...document.querySelectorAll('input[name="mode"]')].forEach(el=>el.addEventListener("input",refresh));
async function health(){
 try{
 const r=await fetch("/api/status",{cache:"no-store"});const d=await r.json();if(!r.ok)throw new Error("Sessão expirada");
 ready=!!d.configured;
 $("apiState").textContent=ready?"● API de likes configurada no servidor. Pronta para receber pedidos.":"● API de likes ainda sem chave no servidor. O painel está online, mas os envios não estão disponíveis.";
 $("apiState").classList.toggle("active",ready);
 }catch(e){ready=false;$("apiState").textContent="Não foi possível consultar a integração.";}
 refresh();
}
send.addEventListener("click",async()=>{
 if(!valid())return;
 const val={uid:uid.value.trim(),quantity:+quantity.value,mode:mode(),approved:approved.checked};
 send.disabled=true;result("Solicitando ao provedor…");
 try{
 const d=await jsonpost("/api/likes",val);
 let msg=d.message||"Resposta recebida.";
 if(d.scheduleId)msg+="\nIdentificador do agendamento: "+d.scheduleId;
 if(d.before!=null && d.after!=null)msg+="\nLikes antes: "+d.before+" | depois: "+d.after;
 result(msg,!d.ok);
 }catch(e){result(e.message,true);}
 finally{refresh();}
});
$("logout").addEventListener("click",async()=>{try{await jsonpost("/logout",{});}catch{}location.replace("/login");});
health();refresh();
})();