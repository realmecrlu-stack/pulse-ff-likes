(() => {
"use strict";
const $ = id => document.getElementById(id);
const token=$("token"), bio=$("bio"), count=$("count"), lines=$("lines"), result=$("result"), send=$("send");
const csrf=document.querySelector('meta[name="csrf-token"]').content;
const setStatus=(message,kind)=>{result.textContent=message;result.className="status "+(kind||"");};
const valid=()=>Array.from(bio.value).length>0 && Array.from(bio.value).length<=300 && bio.value.split("\n").length<=3 && !!token.value.trim();
function render(){
 const chars=Array.from(bio.value).length, nlines=bio.value.split("\n").length;
 count.textContent=chars+" / 300 caracteres";
 lines.textContent=nlines+" / 3 linhas";
 count.classList.toggle("invalid",chars>300||chars===0);
 lines.classList.toggle("invalid",nlines>3);
 $("bar").style.width=Math.min(100,chars/300*100)+"%";
 $("livebio").textContent=bio.value||"Sua assinatura aparecerá aqui.";
 send.disabled=!valid();
}
async function request(path,data){
 const r=await fetch(path,{method:"POST",credentials:"same-origin",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:JSON.stringify(data)});
 const j=await r.json();
 if(!r.ok) throw new Error(j.error || "Erro HTTP "+r.status);
 return j;
}
token.addEventListener("input",render);
bio.addEventListener("input",render);
$("toggle").addEventListener("click",()=>{token.type=token.type==="password"?"text":"password";$("toggle").textContent=token.type==="password"?"Mostrar":"Ocultar";});
send.addEventListener("click",async()=>{
 if(!valid())return;
 const jwt=token.value.trim(), phrase=bio.value;
 send.disabled=true;setStatus("Enviando ao servidor do Free Fire MAX…","");
 try{
   const data=await request("/api/send",{token:jwt,bio:phrase});
   setStatus(data.message,data.status==="unverified"?"warn":"error");
 }catch(e){setStatus("Não foi possível enviar: "+e.message,"error");}
 finally{token.value="";render();}
});
$("logout").addEventListener("click",async()=>{
 try{await request("/logout",{});}catch{}
 token.value="";location.replace("/login");
});
window.addEventListener("pagehide",()=>{token.value="";});
render();
})();