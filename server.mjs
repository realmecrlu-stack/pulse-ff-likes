import http from "node:http";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { FreeFireAPI, LikeAPI } from "@wyzro/freefire-apis";

const key=process.env.INTERNAL_API_KEY||"";
const credentialPath=path.resolve("node_modules/@wyzro/freefire-apis/config/credentials/BR.yaml");
const guestPath=path.resolve("runtime-guest.json");
let registering=null, busy=false;
const attempted=new Map();

function reply(res,status,data){const p=Buffer.from(JSON.stringify(data));res.writeHead(status,{"content-type":"application/json; charset=utf-8","content-length":p.length,"cache-control":"no-store"});res.end(p);}
function checkKey(v){if(!key||!v)return false;const a=crypto.createHash("sha256").update(String(v)).digest();const b=crypto.createHash("sha256").update(key).digest();return crypto.timingSafeEqual(a,b);}
async function parse(req){let t="";for await(const x of req){t+=x.toString();if(t.length>1500)throw Error("Excesso de dados")}return JSON.parse(t);}
function saveGuest(g){
 if(!/^\d{6,15}$/.test(String(g.uid))||!/^\d{10,20}$/.test(String(g.password)))throw Error("Credenciais convidadas inválidas");
 fs.mkdirSync(path.dirname(credentialPath),{recursive:true});
 fs.writeFileSync(credentialPath,'- uid: "'+g.uid+'"\n  password: "'+g.password+'"\n',{mode:0o600});
}
async function guestReady(){
 if(fs.existsSync(credentialPath) && fs.readFileSync(credentialPath,"utf8").includes("- uid:"))return;
 if(fs.existsSync(guestPath)){saveGuest(JSON.parse(fs.readFileSync(guestPath,"utf8")));return}
 if(registering)return registering;
 registering=(async()=>{
   const guest=await new FreeFireAPI().register("BR");
   saveGuest(guest);
   fs.writeFileSync(guestPath,JSON.stringify({uid:String(guest.uid),password:String(guest.password)}),{mode:0o600});
 })();
 try{await registering}finally{registering=null}
}
async function serve(req,res){
 const u=new URL(req.url,"http://localhost");
 if(u.pathname==="/healthz"&&req.method==="GET")return reply(res,200,{ok:true,configured:true,oneGuestLimit:1});
 if(u.pathname!=="/send"||req.method!=="POST")return reply(res,404,{error:"Não encontrado"});
 if(!checkKey(req.headers["x-internal-key"]))return reply(res,401,{error:"Acesso restrito."});
 let data;try{data=await parse(req)}catch{return reply(res,400,{error:"JSON inválido."})}
 const uid=String(data.uid||"");const qty=Number(data.quantity);
 if(!/^\d{6,15}$/.test(uid)||!Number.isInteger(qty)||qty<1||qty>100)return reply(res,400,{error:"UID ou quantidade inválida."});
 if(busy)return reply(res,429,{error:"Outra solicitação em andamento."});
 const date=new Date().toLocaleDateString("en-CA",{timeZone:"America/Bahia"});
 if(attempted.has(date+"_"+uid))return reply(res,429,{error:"Uma tentativa já foi feita hoje para este UID."});
 busy=true;
 try{
  await guestReady();
  const result=await new LikeAPI().sendLikes(uid,"BR",1);
  if(result.successCount>0)attempted.set(date+"_"+uid,true);
  reply(res,200,{status:result.successCount>0?"accepted_unverified":"failed",requested:qty,acceptedRequests:Number(result.successCount||0),
    message:result.successCount>0?"Pedido de um like aceito no endpoint. Confira a contagem no jogo.":"Nenhum like foi confirmado pelo endpoint.",
    limitation:"Sem API paga, esta instalação só dispõe de uma conta convidada. A quantidade solicitada não garante entrega."});
 }catch(e){reply(res,503,{status:"failed",message:"Falha na API gratuita: "+String(e?.message||"desconhecida").slice(0,190)})}
 finally{busy=false}
}
http.createServer((req,res)=>{serve(req,res).catch(()=>reply(res,500,{error:"Erro inesperado"}))}).listen(Number(process.env.PORT||10000),"0.0.0.0",()=>console.log("Free guest like API ready"));
