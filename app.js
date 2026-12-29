(()=>{
"use strict";
const $=id=>document.getElementById(id);
const uid=$("uid"),quantity=$("quantity"),send=$("send"),output=$("result");
const csrf=document.querySelector('meta[name="csrf-token"]').content;
let connected=false;
const mode=()=>document.querySelector('input[name="mode"]:checked').value;
function refresh(){
 const count=Number(quantity.value);
 $("dailyInfo").classList.toggle("hidden",mode()!=="daily");
 $("showUid").textContent=uid.value.trim()||"Nenhum";
 $("showCount").textContent=quantity.value||"—";
 $("showMode").textContent=mode()==="today"?"Só hoje":"Diariamente (indisponível)";
 send.disabled=!connected || mode()!=="today" || !/^[0-9]{6,15}$/.test(uid.value.trim()) || !Number.isInteger(count)||count<1||count>100;
}
function status(message,error=false){output.textContent=message;output.className="status "+(error?"error":"warn");}
async function check(){
 try{
  const r=await fetch("/api/status",{cache:"no-store"});
  if(!r.ok)throw Error("Sessão expirada");
  const data=await r.json();connected=!!data.configured;
  $("apiState").textContent=connected?"● Nossa API de likes está conectada. Sem chave paga ou anúncio.":"● A API própria ainda não está conectada.";
  $("apiState").classList.toggle("active",connected);
 }catch(e){connected=false;$("apiState").textContent="A API não está respondendo no momento.";}
 refresh();
}
[uid,quantity,...document.querySelectorAll('input[name="mode"]')].forEach(el=>el.addEventListener("input",refresh));
send.addEventListener("click",async()=>{
 if(send.disabled)return;
 send.disabled=true;status("Solicitando um like pelo servidor próprio…");
 const payload={uid:uid.value.trim(),quantity:Number(quantity.value),mode:"today"};
 try{
  const r=await fetch("/api/likes",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:JSON.stringify(payload)});
  const data=await r.json();
  if(!r.ok || !data.ok)throw Error(data.error||data.message||"Falha no envio");
  status((data.message||"Requisição concluída.")+"\nTentativas aceitas pelo endpoint: "+String(data.likes??0)+". Confirme o resultado no seu perfil.");
 }catch(e){status(e.message||"Não foi possível concluir.",true)}
 finally{refresh();}
});
$("logout").addEventListener("click",async()=>{
 try{await fetch("/logout",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:"{}"});}catch{}
 location.replace("/login");
});
check();
})();