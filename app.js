(()=>{
"use strict";
const $=id=>document.getElementById(id);
const uid=$("uid"),quantity=$("quantity"),send=$("send"),output=$("result");
const csrf=document.querySelector('meta[name="csrf-token"]').content;
let connected=false;let sendingEnabled=false;
const mode=()=>document.querySelector('input[name="mode"]:checked').value;
function refresh(){
 const count=Number(quantity.value);
 $("dailyInfo").classList.toggle("hidden",mode()!=="daily");
 $("showUid").textContent=uid.value.trim()||"Nenhum";
 $("showCount").textContent=quantity.value||"—";
 $("showMode").textContent=mode()==="today"?"Só hoje":"Diariamente (indisponível)";
 send.disabled=!connected || !sendingEnabled || mode()!=="today" || !/^[0-9]{6,15}$/.test(uid.value.trim()) || !Number.isInteger(count)||count<1||count>1;
}
function status(message,error=false){output.textContent=message;output.className="status "+(error?"error":"warn");}
async function check(){
 try{
  const r=await fetch("/api/status",{cache:"no-store"});
  if(!r.ok)throw Error("Sessão expirada");
  const data=await r.json();connected=!!data.configured; sendingEnabled=!!data.sendingEnabled;
  $("apiState").textContent=connected&&!sendingEnabled?"● Servidor online, mas o último teste entregou 0 likes. Envios pausados para não gerar tentativas inúteis.":connected?"● API ativa.":"● A API própria não está conectada.";
  $("apiState").classList.toggle("active",connected && sendingEnabled);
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
  status((data.message||"Requisição concluída.")+"\nLikes verificados: +"+String(data.likes??0)+(data.before!=null&&data.after!=null?" | Antes: "+data.before+" | Depois: "+data.after:""));
 }catch(e){status(e.message||"Não foi possível concluir.",true)}
 finally{refresh();}
});
$("inspect").addEventListener("click",async()=>{
 const id=uid.value.trim();
 const inspect=$("inspect"), box=$("inspection");
 // Keep current lookup and validation messages together.
 output.textContent="";
 output.className="status";
 if(!/^[0-9]{6,15}$/.test(id)){
   box.textContent="Digite um UID válido para consultar o contador.";
   box.className="status error";
   return;
 }
 inspect.disabled=true;
 box.textContent="Consultando contador do perfil...";
 box.className="status";
 try{
   const response=await fetch("/api/likes-count",{method:"POST",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:JSON.stringify({uid:id}),credentials:"same-origin"});
   const data=await response.json();
   if(!response.ok||!data.ok)throw Error(data.error||"Não foi possível ler os likes.");
   box.textContent="Conta: "+String(data.nickname||"não informado")+" | Likes atuais: "+data.likes+". Consulta de leitura, sem enviar likes.";
   box.className="status warn";
 }catch(e){box.textContent=e.message;box.className="status error";}
 finally{inspect.disabled=false;}
});
$("logout").addEventListener("click",async()=>{
 try{await fetch("/logout",{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:"{}"});}catch{}
 location.replace("/login");
});
check();
})();