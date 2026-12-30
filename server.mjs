import http from "node:http";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { FreeFireAPI, LikeAPI, getCommonHeaders } from "@wyzro/freefire-apis";
import { exchangeEatForJwt } from "./eat-login.mjs";


// A versão upstream codifica o UID como bytes de uma string (wire type 2).
// O schema real de LikeProfile exige uint64 no campo 1 (wire type 0).
// Corrigimos a codificação sem tocar no restante da autenticação.
function pbVarint(value){
  let n=BigInt(value);
  if(n<0n || n>18446744073709551615n)throw Error("UID fora da faixa uint64");
  const output=[];
  do{
    let b=Number(n&127n);
    n >>= 7n;
    if(n>0n)b|=128;
    output.push(b);
  }while(n>0n);
  return Buffer.from(output);
}
function correctLikePayload(targetUid,region) {
  if(!/^\d{6,15}$/.test(String(targetUid))) throw Error("UID inválido");
  if(!/^[A-Z]{2,4}$/.test(region)) throw Error("Região inválida");
  const reg=Buffer.from(region,"utf8");
  const body=Buffer.concat([Buffer.from([0x08]),pbVarint(targetUid),Buffer.from([0x12]),pbVarint(reg.length),reg]);
  const settings=fs.readFileSync(path.resolve("node_modules/@wyzro/freefire-apis/config/settings.yaml"),"utf8");
  const aesKey=settings.match(/^AE_MAIN_KEY:\s*"([^"]+)"/m)?.[1];
  const aesIv=settings.match(/^AE_MAIN_IV:\s*"([^"]+)"/m)?.[1];
  if(!aesKey||!aesIv)throw Error("Chave AES indisponível");
  const cipher=crypto.createCipheriv("aes-128-cbc",Buffer.from(aesKey),Buffer.from(aesIv));
  return Buffer.concat([cipher.update(body),cipher.final()]);
}
LikeAPI.prototype._createLikePayload=correctLikePayload;
console.log("[Protocol] LikeProfile uint64 wire-format patch enabled");

const key=process.env.INTERNAL_API_KEY||"";
const credentialPath=path.resolve("node_modules/@wyzro/freefire-apis/config/credentials/BR.yaml");
const guestPath=path.resolve("runtime-guest.json");
let registering=null, busy=false;
const attempted=new Map();
const tokenLikeAttempts=new Map();

function reply(res,status,data){const p=Buffer.from(JSON.stringify(data));res.writeHead(status,{"content-type":"application/json; charset=utf-8","content-length":p.length,"cache-control":"no-store"});res.end(p);}
function checkKey(v){if(!key||!v)return false;const a=crypto.createHash("sha256").update(String(v)).digest();const b=crypto.createHash("sha256").update(key).digest();return crypto.timingSafeEqual(a,b);}
async function parse(req){let t="";for await(const x of req){t+=x.toString();if(t.length>1500)throw Error("Excesso de dados")}return JSON.parse(t);}
function sha256Password(value){
  if(typeof value!=="string") throw Error("Senha de convidado inválida");
  if(/^[A-F0-9]{64}$/.test(value)) return value;
  if(/^\d{10,20}$/.test(value)) return crypto.createHash("sha256").update(value).digest("hex").toUpperCase();
  throw Error("Formato de senha convidada inválido");
}
function saveGuest(g){
  if(!/^\d{6,15}$/.test(String(g.uid))) throw Error("UID convidado inválido");
  const passwordHash=sha256Password(String(g.passwordHash||g.password||""));
  fs.mkdirSync(path.dirname(credentialPath),{recursive:true});
  fs.writeFileSync(credentialPath,'- uid: "'+g.uid+'"\n  password: "'+passwordHash+'"\n',{mode:0o600});
}
function repairExistingCredential(){
  if(!fs.existsSync(credentialPath)) return false;
  const content=fs.readFileSync(credentialPath,"utf8");
  const m=content.match(/- uid:\s*"(\d{6,15})"\s*\n\s*password:\s*"([^"]+)"/);
  if(!m) return false;
  const hashed=sha256Password(m[2]);
  if(m[2]!==hashed) saveGuest({uid:m[1],passwordHash:hashed});
  return true;
}
async function guestReady(){
  if(repairExistingCredential()) return;
  if(fs.existsSync(guestPath)){saveGuest(JSON.parse(fs.readFileSync(guestPath,"utf8")));return}
  if(registering) return registering;
  registering=(async()=>{
    const guest=await new FreeFireAPI().register("BR");
    if(!guest || !guest.uid || !guest.passwordHash) throw Error("Registro convidado sem passwordHash");
    const saved={uid:String(guest.uid),passwordHash:String(guest.passwordHash)};
    saveGuest(saved);
    fs.writeFileSync(guestPath,JSON.stringify(saved),{mode:0o600});
  })();
  try{await registering}finally{registering=null}
}

function getSavedGuest() {
 const text=fs.readFileSync(credentialPath,"utf8");
 const match=text.match(/- uid:\s*"(\d{6,15})"\s*\n\s*password:\s*"([A-F0-9]{64})"/);
 if(!match)throw Error("Conta convidada sem credenciais válidas");
 return {uid:match[1],password:match[2]};
}
async function readLikes(api, targetUid){
 const data=await api.getPlayerProfile(targetUid);
 const liked=Number(data?.basicinfo?.liked);
 if(!Number.isSafeInteger(liked) || liked<0)throw Error("Contador de likes indisponível na consulta de perfil");
 const accountId=String(data?.basicinfo?.accountid||"");
 if(accountId !== targetUid)throw Error("O UID retornado não corresponde ao solicitado");
 return {count:liked, nickname:String(data?.basicinfo?.nickname||"").slice(0,75)};
}
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));

async function serve(req,res){
 const u=new URL(req.url,"http://localhost");
 if(u.pathname==="/healthz"&&req.method==="GET")return reply(res,200,{ok:true,configured:true,oneGuestLimit:1,credentialFormat:"sha256-upper",lastAttemptSuccess:attempted.size>0});
 if(!["/send","/inspect","/eat-jwt","/send-eat"].includes(u.pathname)||req.method!=="POST")return reply(res,404,{error:"Não encontrado"});
 if(!checkKey(req.headers["x-internal-key"]))return reply(res,401,{error:"Acesso restrito."});
 let data;try{data=await parse(req)}catch{return reply(res,400,{error:"JSON inválido."})}
 if(u.pathname==="/eat-jwt"){
   // Server-to-server only. Never log EAT or JWT.
   try{
     const expectedUid=String(data.expectedUid||"");
     const token=String(data.eat||"");
     if(token.length>1300)return reply(res,400,{ok:false,error:"Link EAT demasiado longo"});
     const result=await exchangeEatForJwt(token,expectedUid);
     return reply(res,200,{ok:true,uid:result.uid,region:result.region,jwt:result.jwt});
   }catch(e){
     return reply(res,422,{ok:false,error:String(e?.message||"Não foi possível autenticar o EAT").slice(0,170)});
   }
 }
 if(u.pathname==="/send-eat"){
   // Single explicit attempt using the authenticated user as sender, never anonymous guest.
   const senderUid=String(data.senderUid||"");
   const targetUid=String(data.uid||"");
   const authInput=String(data.eat||"");
   if(!/^\d{6,15}$/.test(senderUid)||!/^\d{6,15}$/.test(targetUid)){
     return reply(res,400,{ok:false,error:"Informe os UIDs válidos da conta emissora e do destino."});
   }
   if(senderUid===targetUid)return reply(res,400,{ok:false,error:"O Free Fire pode ignorar curtidas no próprio perfil. Use outro UID como destino."});
   if(authInput.length<60||authInput.length>1300)return reply(res,400,{ok:false,error:"Link EAT ou token inválido."});
   if(busy)return reply(res,429,{ok:false,error:"Já existe um teste de envio em andamento."});
   const attemptKey=senderUid+"_"+targetUid;
   const now=Date.now();
   const last=tokenLikeAttempts.get(attemptKey)||0;
   if(now-last<600000)return reply(res,429,{ok:false,error:"Limite de segurança: 10 minutos entre testes com as mesmas contas."});
   busy=true;
   try{
     // Only authenticate a sender when an independent counter reading works.
     await guestReady();
     const guest=getSavedGuest();
     const reader=new FreeFireAPI("BR");
     await reader.login(guest.uid,guest.password);
     const before=await readLikes(reader,targetUid);
     const auth=await exchangeEatForJwt(authInput,senderUid);
     tokenLikeAttempts.set(attemptKey,Date.now());
     const base=getCommonHeaders();
     const payload=new LikeAPI()._createLikePayload(targetUid,"BR");
     const controller=new AbortController();
     const timeout=setTimeout(()=>controller.abort(),22000);
     let httpStatus=0;
     try{
       const response=await fetch("https://client.us.freefiremobile.com/LikeProfile",{
         method:"POST",signal:controller,redirect:"error",body:payload,
         headers:{
           "User-Agent":base["User-Agent"],"Connection":"Keep-Alive",
           "Content-Type":"application/octet-stream",
           "Authorization":"Bearer "+auth.jwt,
           "X-Unity-Version":base["X-Unity-Version"],
           "X-GA":base["X-GA"],
           "ReleaseVersion":base["ReleaseVersion"],
           "X-GA-SV":String(Math.floor(Date.now()/1000))
         }
       });
       httpStatus=response.status;
       await response.arrayBuffer();
     }finally{clearTimeout(timeout);}
     let after=before;
     let readError="";
     for(const delay of [1800,3800,6800]){
       await sleep(delay);
       try{
         after=await readLikes(reader,targetUid);
         if(after.count>before.count)break;
       }catch(err){readError="Consulta posterior não disponível";break;}
     }
     const gained=Math.max(0,after.count-before.count);
     const verified=gained>0;
     const msg=verified?
       "O contador aumentou em +"+gained+" like(s). Entrega confirmada!":
       readError?
         "O servidor respondeu HTTP "+httpStatus+", mas não foi possível verificar o contador após o envio.":
         "Likes antes: "+before.count+" | depois: "+after.count+". A requisição respondeu HTTP "+httpStatus+"; nenhum like foi confirmado.";
     console.log("[TokenLike]",JSON.stringify({http:httpStatus,verified,delta:gained,before:before.count,after:after.count}));
     return reply(res,200,{ok:verified,status:verified?"verified":"not_verified",http:httpStatus,likes:gained,before:before.count,after:after.count,message:msg});
   }catch(e){
     // Never log or send back credentials. Only sanitized error categories.
     const message=String(e?.message||"falha");
     const safe=/^O EAT é de outra conta|^A conta autenticada|^Link EAT|^UID|^A autenticação|^O login|^O Free Fire|^Token EAT|^O servidor Garena|^O serviço Garena|^A Garena|^O EAT|^A consulta|^Formato EAT/.test(message)?message:"Falha de autenticação ou comunicação com o jogo.";
     console.log("[TokenLike] attempt failed (no credentials in logs)");
     return reply(res,503,{ok:false,status:"failed",likes:0,error:safe,message:safe});
   }finally{busy=false;}
 }
 const uid=String(data.uid||"");const qty=Number(data.quantity);
 if(!/^\d{6,15}$/.test(uid))return reply(res,400,{error:"UID inválido."});
 if(u.pathname==="/inspect"){
   try{
     await guestReady();
     const guest=getSavedGuest();
     const api=new FreeFireAPI("BR");
     await api.login(guest.uid,guest.password);
     const profile=await readLikes(api,uid);
     return reply(res,200,{ok:true,uid,likes:profile.count,nickname:profile.nickname,verifiedBy:"GetPlayerPersonalShow",readOnly:true});
   }catch(e){return reply(res,503,{ok:false,error:"A consulta do contador falhou: "+String(e?.message||"erro").slice(0,180)});}
 }
 if(!Number.isInteger(qty)||qty<1||qty>100)return reply(res,400,{error:"Quantidade inválida."});
 if(busy)return reply(res,429,{error:"Outra solicitação em andamento."});
 const date=new Date().toLocaleDateString("en-CA",{timeZone:"America/Bahia"});
 if(attempted.has(date+"_"+uid))return reply(res,429,{error:"Uma tentativa já foi feita hoje para este UID."});
 busy=true;
 try{
  await guestReady();
  const guest=getSavedGuest();
  const reader=new FreeFireAPI("BR");
  // Rejeita envio cego se não conseguir estabelecer o contador inicial.
  await reader.login(guest.uid,guest.password);
  const before=await readLikes(reader,uid);
  const result=await new LikeAPI().sendLikes(uid,"BR",1);
  console.log("[Likes] LikeProfile response",JSON.stringify({accepted:Number(result?.successCount||0),failed:Number(result?.failedCount||0)}));
  let after=before;
  let verificationError=null;
  if(Number(result?.successCount||0)>0){
   for(const delay of [1200,3200,6500]){
    await sleep(delay);
    try{
     after=await readLikes(reader,uid);
     if(after.count>before.count)break;
    }catch(err){verificationError=String(err?.message||"erro na leitura do contador");break;}
   }
  }
  const increase=Math.max(0,after.count-before.count);
  const verified=increase>0;
  if(verified)attempted.set(date+"_"+uid,true);
  console.log("[Likes] Verification",JSON.stringify({before:before.count,after:after.count,verified,transportAccepted:Number(result?.successCount||0)}));
  return reply(res,200,{
    status:verified?"verified":Number(result?.successCount||0)>0?"not_verified":"rejected",
    requested:qty,
    before:before.count,
    after:after.count,
    verifiedLikes:increase,
    transportAccepted:Number(result?.successCount||0),
    nickname:before.nickname,
    verified,
    message:verified?
     "Aumento de "+increase+" like(s) confirmado no contador do perfil!":
     verificationError?"Resposta do endpoint recebida, mas a consulta posterior falhou. Não foi possível confirmar likes.":
     Number(result?.successCount||0)>0?
       "O servidor recebeu a requisição, mas o contador permaneceu em "+before.count+". Não consideramos isso um like entregue.":
       "A requisição não gerou likes: o contador do perfil permaneceu em "+before.count+"."
   });
 }catch(e){
  const errorText=String(e?.message||"desconhecido").slice(0,210);
  console.log("[Likes] Error",errorText);
  return reply(res,503,{status:"failed",verified:false,message:"Não foi possível verificar e enviar likes: "+errorText});
 }
 finally{busy=false}
}
const serverPort=Number(process.env.PORT||10000);
http.createServer((req,res)=>{serve(req,res).catch(()=>reply(res,500,{error:"Erro inesperado"}))}).listen(serverPort,"0.0.0.0",()=>{
 console.log("Free guest like API ready");
 if(process.env.DIAG_GUEST_LEVEL==="1"){
   setTimeout(async()=>{
     try{
       await guestReady();
       const guest=getSavedGuest();
       const reader=new FreeFireAPI("BR");
       await reader.login(guest.uid,guest.password);
       const profile=await reader.getPlayerProfile(guest.uid);
       const info=profile?.basicinfo||{};
       console.log("[Sender diagnostic]",JSON.stringify({
         level:info.level??null,region:info.region??null,accountType:"new-guest",
         note:"LikeProfile HTTP 200 does not verify game-side like count"
       }));
     }catch(e){console.log("[Sender diagnostic] failed",String(e?.message||e).slice(0,180));}
   },3000);
 }
 const uid=process.env.LIKE_SMOKE_UID;
 if(/^\d{6,15}$/.test(uid||"") && key){
   setTimeout(async()=>{
     try{
       const response=await fetch("http://127.0.0.1:"+serverPort+"/send",{
         method:"POST",headers:{"Content-Type":"application/json","X-Internal-Key":key},
         body:JSON.stringify({uid,quantity:1})
       });
       const result=await response.json();
       console.log("[Single-run validation]",JSON.stringify({status:result.status,verified:result.verified||false,before:result.before,after:result.after,error:result.message||result.error,http:response.status}));
     }catch(e){
       console.log("[Single-run validation] error",String(e?.message||e).slice(0,120));
     }
   },2500);
 }
});
