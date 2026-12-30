import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

const CONFIG = path.resolve("node_modules/@wyzro/freefire-apis/config/settings.yaml");
const FIXED_CALLBACK = "https://api-otrss.garena.com/support/callback/";
const INSPECT_URL = "https://100067.connect.garena.com/oauth/token/inspect";
const LOGIN_HOSTS = [".ppmainecoonghj.com",".ggpolarbear.com",".ggblueshark.com",".freefiremobile.com",".freefireind.in"];
const isTrustedLogin = hostname=>LOGIN_HOSTS.some(s=>hostname.toLowerCase().endsWith(s));
const isJwt = s=>typeof s==="string" && /^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/.test(s);
const fail=message=>{throw new Error(message);};
function settings(){
 const text=fs.readFileSync(CONFIG,"utf8");
 const val=k=>{
  const m=text.match(new RegExp("^"+k+":\\s*[\\x22']([^\\x22']+)[\\x22']","m"));
  if(!m)fail("Configuração de protocolo indisponível");
  return m[1];
 };
 return {
  key:val("AE_MAIN_KEY"),iv:val("AE_MAIN_IV"),login:val("URL_MAJOR_LOGIN"),
  secure:val("LOGIN_SECURE_TOKEN"),version:val("CLIENT_VERSION"),
  versionCode:val("CLIENT_VERSION_CODE"),release:val("HEADERS_COMMON_RELEASE_VERSION"),
  versionInfo:val("URL_VERSION_INFO"),agent:val("HEADERS_COMMON_USER_AGENT"),
  unity:val("HEADERS_COMMON_X_UNITY_VERSION"),
 };
}
function parseEat(raw, expectedUid){
 const data=String(raw||"").trim();
 let eat,uid=null,region="BR";
 if(data.startsWith("https://")){
  let url;
  try{url=new URL(data);}catch{fail("Link EAT inválido");}
  if(!["discstore.kiosgamer.co.id","ticket.kiosgamer.co.id"].includes(url.hostname.toLowerCase()))fail("O link não pertence aos domínios EAT esperados");
  if(url.username||url.password||url.port)fail("Link EAT inválido");
  eat=url.searchParams.get("eat");
  uid=url.searchParams.get("account_id");
  region=(url.searchParams.get("region")||"BR").toUpperCase();
 }else{
  eat=data;
 }
 if(!/^[a-f0-9]{60,1024}$/i.test(eat||""))fail("Formato EAT inválido ou incompleto");
 if(!/^\d{6,15}$/.test(expectedUid||""))fail("UID esperado inválido");
 if(uid && uid!==expectedUid)fail("O UID do link EAT é diferente do UID selecionado");
 if(region!=="BR")fail("O servidor do link EAT não é BR");
 return {eat,expectedUid,region};
}
async function fetchBound(url,options={},ms=18000){
 const ctrl=new AbortController();
 const timer=setTimeout(()=>ctrl.abort(),ms);
 try{return await fetch(url,{...options,redirect:"manual",signal:ctrl.signal,cache:"no-store"});}
 finally{clearTimeout(timer);}
}
async function eatToAccess(eat,uid){
 // Token is sent directly to a Garena-operated endpoint, never third-party converter APIs.
 const url=new URL(FIXED_CALLBACK);
 url.searchParams.set("access_token",eat);
 let r;
 try{r=await fetchBound(url,{headers:{"Accept":"*/*","Referrer-Policy":"no-referrer"}},19000);}
 catch{fail("O serviço Garena de autenticação não respondeu");}
 if(![301,302,303,307,308].includes(r.status))fail("A Garena não reconheceu o EAT ou não ofereceu a conversão");
 const loc=r.headers.get("location");
 let target;
 try{target=new URL(loc,FIXED_CALLBACK);}catch{fail("Resposta de autenticação sem redirecionamento válido");}
 if(target.protocol!=="https:" || target.hostname.toLowerCase()!=="help.garena.com")fail("A autenticação não retornou um endereço Garena confiável");
 const hash=target.hash.startsWith("#")?new URLSearchParams(target.hash.slice(1)):new URLSearchParams();
 const access=target.searchParams.get("access_token")||hash.get("access_token");
 const callbackUid=target.searchParams.get("account_id")||target.searchParams.get("uid");
 if(callbackUid && callbackUid!==uid)fail("O EAT é de outra conta");
 if(!access||!/^[a-zA-Z0-9._~-]{20,2048}$/.test(access))fail("O EAT não gerou um token de acesso válido");
 return access;
}
async function inspectAccess(access){
 const u=new URL(INSPECT_URL);
 u.searchParams.set("token",access);
 let r;
 try{r=await fetchBound(u,{headers:{"Accept":"application/json"}},15000);}
 catch{fail("Falha na verificação de sessão Garena");}
 if(r.status!==200)fail("Token EAT expirado ou rejeitado pela Garena");
 let data;
 try{data=await r.json();}catch{fail("Resposta inesperada na inspeção de acesso");}
 const openId=String(data?.open_id||data?.openId||"");
 const platform=Number(data?.platform||data?.platform_type||4);
 if(!/^[a-zA-Z0-9_-]{5,180}$/.test(openId)||!Number.isInteger(platform)||platform<1||platform>20)fail("A autenticação não retornou dados válidos da conta");
 return {openId,platform};
}
function varint(v){
 let n=BigInt(v);
 if(n<0n)fail("Inteiro inválido");
 const o=[];
 do{let b=Number(n&127n);n>>=7n;if(n)b|=128;o.push(b);}while(n);
 return Buffer.from(o);
}
function pbEncode(fields){
 const chunks=[];
 for(const [field,v] of Object.entries(fields).sort((a,b)=>Number(a[0])-Number(b[0]))){
  const i=Number(field);
  if(typeof v==="number"){
   chunks.push(varint(i*8),varint(v));
  }else{
   const b=Buffer.isBuffer(v)?v:Buffer.from(String(v),"utf8");
   chunks.push(varint(i*8+2),varint(b.length),b);
  }
 }
 return Buffer.concat(chunks);
}
function pbDecode(buf){
 const map=new Map();
 let offset=0;
 function read(){
  let n=0n,shift=0n;
  for(let count=0;count<10;count++){
   if(offset>=buf.length)fail("Protobuf incompleto");
   let b=buf[offset++];
   n|=BigInt(b&127)<<shift;
   if(!(b&128))return n;
   shift+=7n;
  }
  fail("Protobuf inválido");
 }
 for(let i=0;i<300 && offset<buf.length;i++){
  const t=read(),field=Number(t>>3n),wire=Number(t&7n);
  if(field<=0||field>10000)break;
  let value;
  if(wire===0)value=read();
  else if(wire===2){
   const length=Number(read());
   if(!Number.isSafeInteger(length)||length<0||length>buf.length-offset)break;
   value=buf.subarray(offset,offset+length);offset+=length;
  }else if(wire===1){if(offset+8>buf.length)break;value=buf.subarray(offset,offset+8);offset+=8;}
  else if(wire===5){if(offset+4>buf.length)break;value=buf.subarray(offset,offset+4);offset+=4;}
  else break;
  if(!map.has(field))map.set(field,[]);
  map.get(field).push(value);
 }
 return map;
}
function buildLogin(openId,access,region,version,secure,platform){
 return pbEncode({
  3:new Date().toISOString().slice(0,19).replace("T"," "),4:"free fire",5:1,
  7:version.clientVersion,8:"Android OS 13 / API-33 (TP1A.220624.014_MOD1/eng.compil.20241021.172233)",
  9:"Handheld",10:"45412",11:"WIFI",12:1280,13:720,14:"360",
  15:"ARM64 FP ASIMD AES | 2256 | 8",16:5459,17:"Mali-G610",
  18:"OpenGL ES 3.2 v1.g18p0-01eac0.cd571ae59e7ea544df5464df2f921592",
  19:"Google|"+crypto.randomUUID(),20:"162.128.225.202",21:"en",
  22:openId,23:String(platform),24:"Handheld",25:"vivo V2238",26:region,
  29:access,30:1,41:"45412",42:"WIFI",
  57:"1ac4b80ecf0478a44203bf8fac6120f5",60:28294,61:23330,62:2268,
  64:23458,65:28294,66:23458,67:28294,70:platform,73:1,
  74:"/data/app/~~WdrRGrSpLpM8bAOBWGlNbA==/com.dts.freefireth-6xEWJNa-_NAixi-6sdVZ4Q==/lib/arm64",
  76:1,77:"5c88d87289ac28a96ef28de08b51e00c|/data/app/~~WdrRGrSpLpM8bAOBWGlNbA==/com.dts.freefireth-6xEWJNa-_NAixi-6sdVZ4Q==/base.apk",
  78:6,79:2,81:"64",83:version.clientVersionCode,85:3,86:"OpenGLES2",
  87:8191,88:4,92:10247,93:"3rd_party",94:secure,95:2000000,
  96:'{"cur_rate":[30,45,60],"support_etc2":false}',97:1,98:1,
  99:String(platform),100:String(platform),104:54817,105:1,
  106:"https://dl.cdn.freefiremobile.com/live/ABHotUpdates/|https://dl-core.cdn.freefiremobile.com/live/ABHotUpdates/|6a424c8e961f5b2ca2bb70259b5a2685",
  107:"1.4ef81b4991eb0446"
 });
}
function parseMajorLogin(response){
 for(const offset of [64,0,8,16,32,48]){
  if(response.length<=offset)continue;
  let parsed;
  try{parsed=pbDecode(response.subarray(offset));}catch{continue;}
  const bytes=parsed.get(8)?.[0];
  const jwt=Buffer.isBuffer(bytes)?bytes.toString("utf8"):"";
  if(isJwt(jwt)){
   const accountId=String(parsed.get(1)?.[0]??"");
   const regionBuf=parsed.get(2)?.[0];
   const region=Buffer.isBuffer(regionBuf)?regionBuf.toString("utf8"):"";
   return {jwt,accountId,region};
  }
 }
 fail("O login do jogo não retornou um JWT válido");
}
async function versionInfo(s){
 let candidate={url:s.login,clientVersion:s.version,clientVersionCode:s.versionCode,release:s.release};
 try{
  const u=new URL(s.versionInfo);
  if(u.protocol!=="https:"||u.hostname!=="version.ggwhitehawk.com")return candidate;
  const params=new URLSearchParams({
   version:s.version,lang:"en",device:"android",channel:"3rd_party",
   appstore:"thirdparty",region:"DEFAULT",release_version:s.release,
   whitelist_version:"1.8.1",whitelist_sp_version:"1.0.0",
   device_name:"vivo V2238",device_CPU:"ARM64 FP ASIMD AES",
   device_GPU:"Mali-G610",device_mem:"5460"
  });
  u.search=params.toString();
  const resp=await fetchBound(u,{headers:{"Accept":"application/json","User-Agent":s.agent,"X-Unity-Version":s.unity,"X-GA-SV":String(Math.floor(Date.now()/1000))}},10000);
  if(resp.status!==200)return candidate;
  const data=await resp.json();
  const root=new URL(String(data.server_url||""));
  if(root.protocol!=="https:"||!isTrustedLogin(root.hostname))return candidate;
  candidate={
   url:root.origin+"/MajorLogin",
   clientVersion:String(data.remote_version||s.version),
   clientVersionCode:String(data.client_version_code||data.version_code||s.versionCode),
   release:String(data.latest_release_version||s.release)
  };
 }catch{}
 return candidate;
}
async function majorLogin(access,openId,platform,region){
 const s=settings(),version=await versionInfo(s);
 const url=new URL(version.url);
 if(url.protocol!=="https:"||!isTrustedLogin(url.hostname)||url.pathname!=="/MajorLogin")fail("Host de autenticação do jogo não confiável");
 const plaintext=buildLogin(openId,access,region,version,s.secure,platform);
 if(Buffer.byteLength(s.key)!==16||Buffer.byteLength(s.iv)!==16)fail("Chave AES de login inválida");
 const cipher=crypto.createCipheriv("aes-128-cbc",Buffer.from(s.key),Buffer.from(s.iv));
 const payload=Buffer.concat([cipher.update(plaintext),cipher.final()]);
 let response;
 try{
  response=await fetchBound(url,{method:"POST",headers:{
   "Accept":"*/*","User-Agent":s.agent,"Connection":"Keep-Alive",
   "X-Unity-Version":s.unity,"X-GA":"v1 1","X-GA-SV":String(Math.floor(Date.now()/1000)),
   "ReleaseVersion":version.release,"Authorization":"Bearer",
   "Content-Type":"application/x-www-form-urlencoded"
  },body:payload},26000);
 }catch{fail("Falha de comunicação com o login do jogo");}
 if(response.status!==200)fail("O login do Free Fire recusou a sessão");
 const bytes=Buffer.from(await response.arrayBuffer());
 if(bytes.length>16384)fail("Resposta excessiva do login do jogo");
 return parseMajorLogin(bytes);
}
export async function exchangeEatForJwt(raw, expectedUid){
 const {eat,region}=parseEat(raw,expectedUid);
 const access=await eatToAccess(eat,expectedUid);
 const {openId,platform}=await inspectAccess(access);
 const result=await majorLogin(access,openId,platform,region);
 if(result.accountId!==expectedUid)fail("O EAT foi autenticado em UID diferente do escolhido");
 if(result.region && result.region!=="BR")fail("A conta autenticada não é do servidor BR");
 return {jwt:result.jwt,uid:result.accountId,region:"BR"};
}
export function inspectEatFormat(raw,expectedUid){
 const data=parseEat(raw,expectedUid);
 return {uid:data.expectedUid,region:data.region,format:"EAT"};
}
