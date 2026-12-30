(()=>{
"use strict";
const $=id=>document.getElementById(id);
window.addEventListener("error",e=>{
 const message=String(e.message||"").slice(0,120);
 if(message)console.error("[PULSE UI]",message);
});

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
 if(typeof renderBio==="function")renderBio();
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
// BIO: editor and update attempt; token is never stored in browser storage.
const bioText=$("bioText"), bioToken=$("bioToken"), bioUid=$("bioUid"), applyBio=$("applyBio"), bioOutput=$("bioResult");
const tokenStatus=$("bioTokenStatus");
const tokenLikeButton=$("tryTokenLike"), tokenLikeOutput=$("tokenLikeResult");
function getTokenType(value){
 const raw=String(value||"").trim();
 if(!raw)return "empty";
 if(/^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(raw))return "jwt";
 if(/^https:\/\//i.test(raw)){
  try{
   const u=new URL(raw);
   const eat=u.searchParams.get("eat")||"";
   if(["discstore.kiosgamer.co.id","ticket.kiosgamer.co.id"].includes(u.hostname.toLowerCase()) && /^[a-f0-9]{60,1024}$/i.test(eat))return "eat";
  }catch(e){}
 }
 if(/^[a-f0-9]{60,1024}$/i.test(raw))return "eat";
 return "invalid";
}

const originalBio=bioText.value;
const shortBioText="Migalhas não são amor; respeito não se implora.";
function setBioStatus(message,error=false){
 bioOutput.textContent=message;
 bioOutput.className="status "+(error?"error":"warn");
}
function renderBio(){
 const chars=Array.from(bioText.value).length;
 const nlines=bioText.value.split("\n").length;
 $("bioCount").textContent=chars+" / 300 caracteres";
 $("bioLines").textContent=nlines+" / 3 linhas";
 $("bioCount").classList.toggle("invalid",chars<1||chars>300);
 $("bioLines").classList.toggle("invalid",nlines>3);
 $("bioBar").style.width=Math.min(100,chars/300*100)+"%";
 $("bioPreview").textContent=bioText.value||"Sua assinatura aparecerá aqui.";
 const type=getTokenType(bioToken.value);
 const senderUid=bioUid.value.trim();
 const validUid=/^[0-9]{6,15}$/.test(senderUid);
 let linkUid="";
 if(type==="eat" && bioToken.value.trim().startsWith("https://")){
  try{linkUid=new URL(bioToken.value.trim()).searchParams.get("account_id")||"";}catch{}
 }
 const matchesUid=!linkUid||linkUid===senderUid;
 if(type==="eat"){
  tokenStatus.textContent=!validUid?"Informe um UID válido para receber a bio.":!matchesUid?
   "O UID do link EAT não corresponde ao UID selecionado. Corrija antes de enviar.":
   "EAT reconhecido pelo formato. Ao clicar em ENVIAR BIO, nosso servidor tentará autenticar diretamente com a Garena, sem conversor de terceiros. Não há garantia de que a bio seja aplicada.";
  tokenStatus.classList.toggle("active",validUid&&matchesUid);
 }else if(type==="jwt"){
  tokenStatus.textContent="JWT reconhecido pelo formato. O envio será feito pelo servidor privado.";
  tokenStatus.classList.add("active");
 }else if(type==="empty"){
  tokenStatus.textContent="Cole um EAT recente. O código será usado somente quando você clicar em ENVIAR BIO ou TESTAR 1 LIKE.";
  tokenStatus.classList.remove("active");
 }else{
  tokenStatus.textContent="Formato inválido. Cole um link HTTPS do Kiosgamer com ?eat= ou o EAT hexadecimal.";
  tokenStatus.classList.remove("active");
 }
 applyBio.disabled=!(chars>0&&chars<=300&&nlines<=3&&validUid&&matchesUid&&(type==="eat"||type==="jwt"));
 const targetUid=uid.value.trim();
 const validTarget=/^[0-9]{6,15}$/.test(targetUid) && targetUid!==bioUid.value.trim();
 tokenLikeButton.disabled=!(connected && validUid && matchesUid && validTarget && type==="eat");
}
function showPanel(panel){
 const isBio=panel==="bio";
 $("bioPanel").classList.toggle("hidden",!isBio);
 $("likesPanel").classList.toggle("hidden",isBio);
 $("tabBio").classList.toggle("active",isBio);
 $("tabLikes").classList.toggle("active",!isBio);
 $("tabBio").setAttribute("aria-selected",String(isBio));
 $("tabLikes").setAttribute("aria-selected",String(!isBio));
}
$("tabBio").addEventListener("click",()=>showPanel("bio"));
$("tabLikes").addEventListener("click",()=>showPanel("likes"));
bioText.addEventListener("input",renderBio);
bioToken.addEventListener("input",renderBio);
bioUid.addEventListener("input",renderBio);
uid.addEventListener("input",renderBio);
$("clearBioToken").addEventListener("click",()=>{bioToken.value="";renderBio();setBioStatus("Campo de autenticação limpo.");});
$("toggleBioToken").addEventListener("click",()=>{
 bioToken.type=bioToken.type==="password"?"text":"password";
 $("toggleBioToken").textContent=bioToken.type==="password"?"Mostrar":"Ocultar";
});
$("shortBio").addEventListener("click",()=>{
 bioText.value=shortBioText;
 renderBio();
 setBioStatus("Versão curta selecionada. Para aplicar no jogo, informe seu token.");
});
$("restoreBio").addEventListener("click",()=>{
 bioText.value=originalBio;
 renderBio();
 setBioStatus("Frase original restaurada.");
});
$("copyBio").addEventListener("click",async()=>{
 try{
  if(!navigator.clipboard?.writeText)throw Error("Cópia automática indisponível neste navegador.");
  await navigator.clipboard.writeText(bioText.value);
  setBioStatus("Texto copiado.");
 }catch(e){bioText.focus();bioText.select();setBioStatus("Selecione e copie o texto da caixa acima.");}
});
applyBio.addEventListener("click",async()=>{
 if(applyBio.disabled)return;
 const tok=bioToken.value.trim();
 const phrase=bioText.value;
 const expectedUid=bioUid.value.trim();
 applyBio.disabled=true;
 setBioStatus("Autenticando e tentando atualizar a bio no UID "+expectedUid+"…");
 try{
  const response=await fetch("/api/send",{
   method:"POST",credentials:"same-origin",
   headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},
   body:JSON.stringify({token:tok,bio:phrase,expectedUid})
  });
  const data=await response.json();
  if(!response.ok)throw Error(data.error||data.message||"Requisição recusada pelo servidor.");
  setBioStatus(data.message||"Resposta recebida. Confira se a bio mudou no jogo.",data.status!=="unverified");
 }catch(e){setBioStatus("Não foi possível aplicar a bio: "+e.message,true);}
 finally{bioToken.value="";renderBio();}
});
tokenLikeButton.addEventListener("click",async()=>{
 if(tokenLikeButton.disabled)return;
 const senderUid=bioUid.value.trim(),targetUid=uid.value.trim();
 const auth=bioToken.value.trim();
 tokenLikeButton.disabled=true;
 tokenLikeOutput.textContent="Testando uma curtida de "+senderUid+" para "+targetUid+" e comparando o contador…";
 tokenLikeOutput.className="status warn";
 try{
  const res=await fetch("/api/like-with-eat",{
   method:"POST",credentials:"same-origin",
   headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},
   body:JSON.stringify({senderUid,uid:targetUid,eat:auth})
  });
  const data=await res.json();
  if(!res.ok)throw Error(data.error||"O envio não pôde ser concluído.");
  const delta=Number(data.likes||0);
  tokenLikeOutput.textContent=data.message||"Nenhum like confirmado.";
  tokenLikeOutput.className="status "+(data.ok&&delta>0?"active":"error");
 }catch(e){
  tokenLikeOutput.textContent=e.message||"A API não confirmou nenhum like.";
  tokenLikeOutput.className="status error";
 }finally{
  bioToken.value="";
  renderBio();
 }
});

window.addEventListener("pagehide",()=>{bioToken.value="";});
showPanel(window.location.hash==="#likes"?"likes":"bio");
renderBio();

check();
})();