(() => {
"use strict";
const $=id=>document.getElementById(id);
const uid=$("uid"), quantity=$("quantity"), send=$("send"), res=$("result");
const mode=()=>document.querySelector('input[name="mode"]:checked').value;
const validUid=()=>/^[0-9]{6,15}$/.test(uid.value.trim());
function refresh(){
 $("dailyInfo").classList.toggle("hidden",mode()!=="daily");
 $("showUid").textContent=uid.value.trim()||"Nenhum";
 $("showCount").textContent=quantity.value||"—";
 $("showMode").textContent=mode()==="today"?"Só hoje":"Diariamente (manual)";
 send.disabled=!validUid() || !(+quantity.value>=1&&+quantity.value<=1000);
}
function showStatus(message,error=false){res.textContent=message;res.className="status "+(error?"error":"warn");}
[uid,quantity,...document.querySelectorAll('input[name="mode"]')].forEach(el=>el.addEventListener("input",refresh));
send.addEventListener("click",()=>{
 if(send.disabled)return;
 const id=uid.value.trim();
 // Abrir diretamente pela ação do usuário para evitar bloqueio de pop-up.
 const opened=window.open("https://fflikes.freefire.dev/pt","_blank","noopener,noreferrer");
 if(navigator.clipboard?.writeText){
   navigator.clipboard.writeText(id).then(()=>showStatus(
      "UID copiado: "+id+
      "\nNo FF Likes, selecione BR, cole o UID, entre na opção gratuita e confirme o envio. "+
      "O provedor define quantos likes entrega; "+quantity.value+" é apenas a quantidade desejada."+
      (mode()==="daily"?"\nPara repetir gratuitamente, volte ao provedor a cada dia. Não há agendamento automático aqui.":"")
   )).catch(()=>showStatus("Site gratuito aberto. Copie manualmente o UID "+id+" e selecione BR no provedor."));
 }else{
   uid.focus();uid.select();
   showStatus("Site gratuito aberto. Copie o UID selecionado e cole no provedor, selecionando BR.");
 }
 if(!opened)showStatus("Abra diretamente https://fflikes.freefire.dev/pt e cole o UID "+id+". Se necessário, permita novas abas.",false);
});
$("logout").addEventListener("click",async()=>{
 const csrf=document.querySelector('meta[name="csrf-token"]').content;
 try{await fetch("/logout",{method:"POST",headers:{"Content-Type":"application/json","X-CSRF-Token":csrf},body:"{}"});}catch{}
 location.replace("/login");
});
$("apiState").textContent="● Alternativa gratuita: o serviço externo oferece envios manuais e recompensas diárias, sujeitos a anúncios, limites e disponibilidade.";
$("apiState").classList.add("active");
refresh();
})();