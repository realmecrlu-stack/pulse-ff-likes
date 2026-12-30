#!/usr/bin/env python3
"""Painel privado de envio de bio Free Fire MAX.

Token usado apenas durante a requisição HTTPS. A resposta HTTP não comprova
que o servidor gravou a assinatura: confirmação exige verificar no jogo.
"""
import hashlib
import hmac
import html
import json
import os
import re
import secrets
import subprocess
import threading
import time
from http import HTTPStatus
from http.cookies import SimpleCookie
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler
from pathlib import Path
from urllib.parse import parse_qs
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError

ROOT=Path(__file__).resolve().parent
ENDPOINT="https://client.us.freefiremobile.com/UpdateSocialBasicInfo"
DEFAULT_BIO="Você implorou por atenção de quem fazia questão de oferecê-la a qualquer outra pessoa. Aceitou ser tratado como sequnda opção, enquanto transformava migalhas em provas de amor. No fim, sua maior humilhacão foi se diminuir tanto para caber na vida de alguém que nunca fez questão da sua presença."
MAX_CHARS=300
MAX_LINES=3
SESSION_LIFETIME=6*3600
KEY=bytes([89,103,38,116,99,37,68,69,117,104,54,37,90,99,94,56])
IV=bytes([54,111,121,90,68,114,50,50,69,51,121,99,104,106,77,37])
SESSIONS={}
ATTEMPTS={}
SEND_LIMIT={}
MUTEX=threading.Lock()
JWT_RE=re.compile(r"^[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+$")

def check_password(password):
    """Site password comes from an env-only PBKDF2 hash, not the repository."""
    try:
        salt=bytes.fromhex(os.environ["BIO_PASSWORD_SALT"])
        target=bytes.fromhex(os.environ["BIO_PASSWORD_HASH"])
        got=hashlib.pbkdf2_hmac("sha256",password.encode("utf-8"),salt,310000)
        return hmac.compare_digest(got,target)
    except (KeyError,ValueError,TypeError):
        return False

def pack_varint(x):
    value=bytearray()
    while x>127:
        value.append((x&127)|128)
        x >>= 7
    value.append(x)
    return bytes(value)

def encode_bio(text):
    v=text.encode("utf-8")
    return b"\x10\x11\x2a\x00\x32\x00\x42"+pack_varint(len(v))+v+b"\x48\x01\x5a\x00\x62\x00"

def encrypt(data):
    try:
        p=subprocess.run(["openssl","enc","-aes-128-cbc","-nosalt","-K",KEY.hex(),"-iv",IV.hex()],
                         input=data,capture_output=True,check=True,timeout=8)
        return p.stdout
    except (FileNotFoundError,subprocess.CalledProcessError,subprocess.TimeoutExpired) as err:
        raise RuntimeError("Criptografia indisponível neste servidor.") from err

def exchange_eat_for_jwt(eat, uid):
    """Private server-to-server EAT exchange. No external token converter used."""
    if not re.fullmatch(r"[0-9]{6,15}", str(uid)):
        raise ValueError("Informe o UID da conta para validar o token EAT.")
    base = os.environ.get("FF_FREE_API_URL", "").rstrip("/")
    internal_key = os.environ.get("FF_FREE_API_KEY", "")
    if not base or not internal_key or not base.startswith("https://"):
        raise RuntimeError("Conversão EAT indisponível: API privada não configurada.")
    req = Request(base + "/eat-jwt", data=json.dumps({
        "eat": eat, "expectedUid": str(uid)
    }).encode("utf-8"), method="POST", headers={
        "Content-Type": "application/json", "X-Internal-Key": internal_key
    })
    try:
        with urlopen(req, timeout=95) as response:
            result = json.loads(response.read(8192).decode("utf-8"))
    except HTTPError as error:
        try:
            failure = json.loads(error.read(4096))
            message = str(failure.get("error", "Token EAT rejeitado ou expirado."))[:190]
        except (ValueError, UnicodeDecodeError):
            message = "Token EAT não autenticado."
        raise RuntimeError(message)
    except (URLError, TimeoutError, OSError, ValueError):
        raise RuntimeError("Não foi possível autenticar o EAT agora.")
    jwt = result.get("jwt")
    verified_uid = str(result.get("uid", ""))
    if not isinstance(jwt, str) or not JWT_RE.fullmatch(jwt) or verified_uid != str(uid):
        raise RuntimeError("A autenticação do EAT não comprovou o UID solicitado.")
    return jwt

def send_to_game(token,text):
    """Attempt profile bio update. HTTP success is NOT evidence of persistence."""
    if not JWT_RE.fullmatch(token) or len(token)>8192:
        raise ValueError("Sessão JWT inválida após autenticação.")
    if not (1<=len(text)<=MAX_CHARS) or text.count("\n")+1>MAX_LINES:
        raise ValueError("Máximo de 300 caracteres e 3 linhas.")
    payload=encrypt(encode_bio(text))
    release=os.environ.get("FF_RELEASE","OB56")
    headers={
        "Authorization":"Bearer "+token,
        "Content-Type":"application/x-www-form-urlencoded",
        "X-Unity-Version":"2018.4.11f1",
        "X-GA":"v1 1",
        "ReleaseVersion":release,
        "User-Agent":"Dalvik/2.1.0 (Linux; U; Android 13; SM-M526B Build/TP1A.220624.014)",
        "Expect":"100-continue"
    }
    status=0
    # A single bounded retry for upstream transient 502/503/504; do not repeat auth or store JWT.
    for attempt in range(2):
        headers["X-GA-SV"]=str(int(time.time()))
        req=Request(ENDPOINT,data=payload,method="POST",headers=headers)
        try:
            with urlopen(req,timeout=24) as upstream:
                status=upstream.status
        except HTTPError as error:
            status=error.code
        except (URLError,TimeoutError,OSError):
            if attempt==0:
                time.sleep(1.2)
                continue
            return {"status":"network_error","http":0,"message":"Não houve resposta do servidor do Free Fire. A alteração não foi confirmada."}
        if status in (502,503,504) and attempt==0:
            time.sleep(1.2)
            continue
        break
    if status==200:
        return {"status":"unverified","http":200,"message":
            "O endpoint recebeu a atualização (HTTP 200), mas o jogo ainda precisa ser conferido. "+
            "A resposta não confirma que a bio de "+str(len(text))+" caracteres foi gravada."}
    if status in (502,503,504):
        return {"status":"upstream_unavailable","http":status,"message":
            "O endpoint UpdateSocialBasicInfo do jogo respondeu HTTP "+str(status)+
            " mesmo após nova tentativa. É uma falha do serviço ou incompatibilidade do protocolo; não é prova de EAT inválido. Nenhuma alteração foi confirmada."}
    if status in (401,403):
        return {"status":"auth_rejected","http":status,"message":
            "O serviço do jogo não aceitou a sessão da conta (HTTP "+str(status)+"). Um token recém-gerado pode ser necessário."}
    return {"status":"rejected","http":status,"message":
        "O jogo recusou a atualização da bio (HTTP "+str(status)+"). O protocolo ou o limite de caracteres pode ter mudado."}

def safe_json_string(x):
    return json.dumps(x,ensure_ascii=False).replace("<","\\u003c").replace(">","\\u003e").replace("&","\\u0026")

class Handler(BaseHTTPRequestHandler):
    server_version="BioPrivate/1.0"
    sys_version=""
    def log_message(self,*unused):
        # Nenhum corpo, JWT ou URL é registrado.
        return

    def reply(self,data,status=200,mime="text/html; charset=utf-8",headers=None):
        if isinstance(data,str): data=data.encode("utf-8")
        self.send_response(status)
        for key,value in {
          "Content-Type":mime,
          "Content-Length":str(len(data)),
          "Cache-Control":"no-store, max-age=0",
          "X-Content-Type-Options":"nosniff",
          "X-Frame-Options":"DENY",
          "Referrer-Policy":"no-referrer",
          "X-Robots-Tag":"noindex, nofollow, noarchive, nosnippet",
          "Content-Security-Policy":"default-src 'self'; script-src 'self'; style-src 'self'; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'",
          "Permissions-Policy":"camera=(), microphone=(), geolocation=()"
        }.items(): self.send_header(key,value)
        if os.environ.get("HTTPS","1")=="1":
            self.send_header("Strict-Transport-Security","max-age=31536000")
        for key,value in (headers or {}).items(): self.send_header(key,value)
        self.end_headers()
        self.wfile.write(data)

    def json_reply(self,data,status=200,headers=None):
        self.reply(json.dumps(data,ensure_ascii=False),status,"application/json; charset=utf-8",headers)

    def redirect(self,path,headers=None):
        self.reply("",303,headers={"Location":path,**(headers or {})})

    def session(self):
        cookie=SimpleCookie()
        try:
            cookie.load(self.headers.get("Cookie",""))
            sid=cookie.get("bio_session")
        except Exception: return None
        if not sid: return None
        with MUTEX:
            value=SESSIONS.get(sid.value)
            if value and value["expires"]>time.time(): return value
            if value: SESSIONS.pop(sid.value,None)
        return None

    def body(self):
        try:
            size=int(self.headers.get("Content-Length","0"))
            if size < 1 or size>14000: return None
            raw=self.rfile.read(size)
            if self.headers.get("Content-Type","").startswith("application/json"):
                obj=json.loads(raw)
            else:
                obj={k:v[0] for k,v in parse_qs(raw.decode("utf-8"),keep_blank_values=True).items()}
            return obj if isinstance(obj,dict) else None
        except (TypeError,ValueError,UnicodeDecodeError): return None

    def do_GET(self):
        path=self.path.split("?",1)[0]
        if path=="/healthz":
            self.reply("ok",mime="text/plain; charset=utf-8")
            return
        if path=="/style.css":
            self.reply((ROOT/"style.css").read_bytes(),mime="text/css; charset=utf-8")
            return
        if path=="/app.js":
            self.reply((ROOT/"app.js").read_bytes(),mime="application/javascript; charset=utf-8")
            return
        if path=="/login":
            if self.session(): self.redirect("/"); return
            self.reply((ROOT/"login.html").read_text(encoding="utf-8"))
            return
        if path=="/":
            session=self.session()
            if not session: self.redirect("/login"); return
            page=(ROOT/"index.html").read_text(encoding="utf-8")
            page=page.replace("__CSRF__",html.escape(session["csrf"],quote=True))
            page=page.replace("__DEFAULT_BIO__",html.escape(DEFAULT_BIO))
            self.reply(page)
            return
        self.json_reply({"error":"Não encontrado"},404)

    def do_POST(self):
        path=self.path.split("?",1)[0]
        args=self.body()
        if args is None: self.json_reply({"error":"Dados inválidos ou excessivos"},400); return
        if path=="/login":
            ip=self.client_address[0]
            now=time.monotonic()
            with MUTEX:
                history=[t for t in ATTEMPTS.get(ip,[]) if now-t<300]
                too_many=len(history)>=8
            if too_many: self.reply("Muitas tentativas. Aguarde 5 minutos.",429,mime="text/plain; charset=utf-8"); return
            password=args.get("password","")
            if isinstance(password,str) and check_password(password):
                sid=secrets.token_urlsafe(48)
                with MUTEX:
                    SESSIONS[sid]={"csrf":secrets.token_urlsafe(32),"expires":time.time()+SESSION_LIFETIME}
                    ATTEMPTS.pop(ip,None)
                cookie=f"bio_session={sid}; Max-Age={SESSION_LIFETIME}; Path=/; HttpOnly; SameSite=Strict"
                if os.environ.get("HTTPS","1")=="1": cookie+="; Secure"
                self.redirect("/",{"Set-Cookie":cookie})
                return
            with MUTEX:
                history.append(now); ATTEMPTS[ip]=history
            self.reply((ROOT/"login.html").read_text(encoding="utf-8").replace("__LOGIN_ERROR__","Senha incorreta."),401)
            return
        session=self.session()
        if not session:
            self.json_reply({"error":"Acesso privado: entre com a senha do site."},401); return
        if not hmac.compare_digest(session["csrf"],self.headers.get("X-CSRF-Token","")):
            self.json_reply({"error":"Sessão expirada. Recarregue a página."},403); return
        if path=="/api/send":
            token=args.get("token","")
            bio=args.get("bio","")
            account_uid=str(args.get("expectedUid","")).strip()
            if not isinstance(token,str) or not isinstance(bio,str):
                self.json_reply({"error":"Token e frase obrigatórios."},400); return
            with MUTEX:
                last=SEND_LIMIT.get(id(session),0)
                now=time.monotonic()
                if now-last<8:
                    self.json_reply({"error":"Aguarde alguns segundos entre os envios."},429); return
                SEND_LIMIT[id(session)]=now
            try:
                credential=token.strip()
                is_eat=bool(re.fullmatch(r"[a-fA-F0-9]{60,1024}",credential)) or (
                    credential.startswith("https://") and "?eat=" in credential
                )
                if is_eat:
                    jwt=exchange_eat_for_jwt(credential,account_uid)
                    result=send_to_game(jwt,bio)
                    result["authMethod"]="EAT"
                    result["accountUid"]=account_uid
                else:
                    result=send_to_game(credential,bio)
                    result["authMethod"]="JWT"
            except ValueError as exc:
                self.json_reply({"error":str(exc)},400); return
            except RuntimeError as exc:
                self.json_reply({"error":str(exc)},503); return
            self.json_reply(result)
            return
        if path=="/logout":
            cookie=SimpleCookie()
            try:
                cookie.load(self.headers.get("Cookie",""))
                sid=cookie.get("bio_session")
            except Exception: sid=None
            if sid:
                with MUTEX: SESSIONS.pop(sid.value,None)
            self.json_reply({"ok":True},headers={"Set-Cookie":"bio_session=; Path=/; Max-Age=0; HttpOnly; SameSite=Strict; Secure"})
            return
        self.json_reply({"error":"Não encontrado"},404)


# --- Painel de likes. Chave da API exclusivamente no ambiente do servidor. ---
from datetime import datetime
from zoneinfo import ZoneInfo
from urllib.parse import urlencode

def provider_request(uid, quantity, mode):
    free_url=os.environ.get("FF_FREE_API_URL","").rstrip("/")
    free_key=os.environ.get("FF_FREE_API_KEY","")
    if free_url and free_key:
        if mode!="today":
            return {"ok":False,"message":"Envio automático diário ainda não está disponível. Você pode solicitar manualmente uma vez por dia."}
        if not re.fullmatch(r"[0-9]{6,15}",str(uid)) or not 1<=quantity<=100:
            raise ValueError("UID inválido ou quantidade acima de 100.")
        request=Request(free_url+"/send",data=json.dumps({"uid":uid,"quantity":quantity}).encode(),method="POST",headers={"Content-Type":"application/json","X-Internal-Key":free_key})
        try:
            with urlopen(request,timeout=105) as upstream:
                result=json.loads(upstream.read(4096))
        except HTTPError as e:
            try: result=json.loads(e.read(4096))
            except: result={"message":"Erro HTTP "+str(e.code)}
            return {"ok":False,"message":str(result.get("message",result.get("error","Falha no servidor.")))}
        except (URLError,TimeoutError,OSError,ValueError):
            return {"ok":False,"message":"Não foi possível consultar nossa API gratuita agora."}
        return {"ok":result.get("status")=="verified" and bool(result.get("verified")),
                "likes":result.get("verifiedLikes",0),
                "transportAccepted":result.get("transportAccepted",0),
                "before":result.get("before"),
                "after":result.get("after"),
                "requested":quantity,
                "message":str(result.get("message","Resposta do servidor."))}
    key=os.environ.get("EMON_API_KEY","").strip()
    if not key: return {"ok":False,"message":"A integração de likes ainda não possui chave de API no servidor. O site está pronto, mas não consegue enviar likes até essa configuração."}
    if mode not in ("today","daily"): raise ValueError("Escolha Só hoje ou Diariamente.")
    if not re.fullmatch(r"[0-9]{6,15}",str(uid)): raise ValueError("UID inválido. Use 6 a 15 números.")
    if quantity not in (100,200): raise ValueError("Este provedor oferece os pacotes 100 ou 200 likes, sujeitos à disponibilidade.")
    today=datetime.now(ZoneInfo("America/Bahia")).strftime("%Y-%m-%d")
    rid=hashlib.sha256(f"pulse:{uid}:{quantity}:{mode}:{today}".encode()).hexdigest()
    params={"key":key,"uid":uid,"like":quantity,"request_id":rid}
    if mode=="daily": params["day"]=365
    target="https://api.freefirelike.com/like?"+urlencode(params)
    req=Request(target,headers={"User-Agent":"PulseFFPrivate/1.0","Accept":"application/json"})
    try:
        with urlopen(req,timeout=32) as response:
            result=json.loads(response.read(120000).decode("utf-8"))
    except HTTPError as exc:
        return {"ok":False,"message":"O provedor recusou a solicitação. HTTP "+str(exc.code)}
    except (URLError,TimeoutError,OSError,ValueError) as exc:
        return {"ok":False,"message":"Não foi possível confirmar a solicitação no provedor."}
    if not isinstance(result,dict): return {"ok":False,"message":"Resposta inesperada do provedor."}
    schedule=result.get("schedule",{}) if isinstance(result.get("schedule"),dict) else {}
    delivered=result.get("LikesGivenByAPI",0)
    try: delivered=max(0,int(delivered))
    except (ValueError,TypeError): delivered=0
    success=result.get("status")==1
    if not success:
        return {"ok":False,"message":"O provedor não aceitou o pedido: "+str(result.get("message","Verifique a API e o pacote."))[:180],"likes":0}
    if mode=="daily":
        sid=str(schedule.get("schedule_id",""))
        if result.get("schedule_already_active"):
            return {"ok":True,"scheduled":True,"likes":0,"scheduleId":sid,
                    "message":"Já existe um agendamento ativo para este UID no provedor. Não foi criado outro."}
        return {"ok":True,"scheduled":bool(sid),"likes":delivered,"scheduleId":sid,
                "nextDate":str(schedule.get("next_run_date","")),"providerTime":str(schedule.get("schedule_time","")),
                "message":("Agendamento recebido pelo provedor. "+"Likes de hoje informados: "+str(delivered)+
                ". Os próximos envios usam horário definido pelo provedor (fuso Asia/Dhaka), não horas aleatórias no Brasil. "
                "Confira a contagem no jogo.")}
    return {"ok":True,"scheduled":False,"likes":delivered,
            "before":result.get("LikesbeforeCommand"),"after":result.get("LikesafterCommand"),
            "message":"Pedido processado pelo provedor. Likes informados: "+str(delivered)+". Confira no seu perfil Free Fire."}

class LikesHandler(Handler):
    def do_GET(self):
        path=self.path.split("?",1)[0]
        if path=="/api/status":
            if not self.session(): self.json_reply({"error":"Entre com a senha do site."},401); return
            self.json_reply({"configured":bool(os.environ.get("FF_FREE_API_URL","") and os.environ.get("FF_FREE_API_KEY","")),
                             "provider":"Open source: contas convidadas","packages":[1],
                             "sendingEnabled":os.environ.get("FF_LIKES_SEND_ENABLED")=="1",
                             "lastVerifiedDelivery":False,
                             "dailyDays":0,"dailyTimezone":"America/Bahia"})
            return
        if path=="/":
            session=self.session()
            if not session: self.redirect("/login"); return
            page=(ROOT/"likes.html").read_text(encoding="utf-8")
            page=page.replace("__CSRF__",html.escape(session["csrf"],quote=True))
            page=page.replace("__DEFAULT_BIO__",html.escape(DEFAULT_BIO))
            self.reply(page)
            return
        return super().do_GET()

    def do_POST(self):
        path=self.path.split("?",1)[0]
        if path=="/api/send": return super().do_POST()
        if path=="/api/likes-count":
            session=self.session()
            if not session: self.json_reply({"error":"Entre com a senha do site."},401); return
            if not hmac.compare_digest(session["csrf"],self.headers.get("X-CSRF-Token","")):
                self.json_reply({"error":"Sessão inválida."},403); return
            values=self.body()
            if not values or not re.fullmatch(r"[0-9]{6,15}",str(values.get("uid",""))):
                self.json_reply({"error":"UID inválido."},400); return
            api=os.environ.get("FF_FREE_API_URL","").rstrip("/")
            key=os.environ.get("FF_FREE_API_KEY","")
            if not api or not key:
                self.json_reply({"error":"API própria não configurada."},503); return
            request=Request(api+"/inspect",data=json.dumps({"uid":str(values["uid"])}).encode(),method="POST",
                            headers={"Content-Type":"application/json","X-Internal-Key":key})
            try:
                with urlopen(request,timeout=50) as upstream:
                    result=json.loads(upstream.read(4096))
            except HTTPError as e:
                try: result=json.loads(e.read(4096))
                except: result={"error":"Falha HTTP "+str(e.code)}
                self.json_reply({"error":str(result.get("error","Não foi possível ler o contador."))},502); return
            except (URLError,TimeoutError,OSError,ValueError):
                self.json_reply({"error":"A consulta não pôde ser concluída."},503); return
            self.json_reply({"ok":result.get("ok",False),"likes":result.get("likes"),"nickname":result.get("nickname"),"uid":result.get("uid")})
            return
        if path=="/api/like-with-eat":
            session=self.session()
            if not session:
                self.json_reply({"error":"Entre com a senha do site."},401); return
            if not hmac.compare_digest(session["csrf"],self.headers.get("X-CSRF-Token","")):
                self.json_reply({"error":"Sessão inválida."},403); return
            values=self.body()
            if not values: self.json_reply({"error":"Dados inválidos."},400); return
            sender=str(values.get("senderUid","")).strip()
            target=str(values.get("uid","")).strip()
            eat=values.get("eat","")
            if not (re.fullmatch(r"[0-9]{6,15}",sender) and re.fullmatch(r"[0-9]{6,15}",target)):
                self.json_reply({"error":"UID emissor ou destino inválido."},400); return
            if sender==target:
                self.json_reply({"error":"Não é possível confirmar curtidas enviadas para a própria conta."},400); return
            if not isinstance(eat,str) or not 60<=len(eat)<=1300:
                self.json_reply({"error":"Link EAT inválido ou incompleto."},400); return
            if not (os.environ.get("FF_FREE_API_URL","") and os.environ.get("FF_FREE_API_KEY","")):
                self.json_reply({"error":"API privada indisponível."},503); return
            api=os.environ["FF_FREE_API_URL"].rstrip("/")
            req=Request(api+"/send-eat",data=json.dumps({"senderUid":sender,"uid":target,"eat":eat}).encode("utf-8"),method="POST",
                        headers={"Content-Type":"application/json","X-Internal-Key":os.environ["FF_FREE_API_KEY"]})
            try:
                with urlopen(req,timeout=110) as upstream:
                    result=json.loads(upstream.read(4096))
            except HTTPError as err:
                try: result=json.loads(err.read(4096))
                except (ValueError,UnicodeDecodeError): result={"error":"Falha na integração de likes."}
                self.json_reply({"error":str(result.get("error",result.get("message","Falha no teste.")))[:210]},502);return
            except (URLError,TimeoutError,OSError,ValueError):
                self.json_reply({"error":"A conexão do teste expirou. Não é possível confirmar o like."},503);return
            success=bool(result.get("ok")) and result.get("status")=="verified" and int(result.get("likes",0))>0
            self.json_reply({"ok":success,"likes":int(result.get("likes",0)) if success else 0,
                "before":result.get("before"),"after":result.get("after"),
                "http":result.get("http"),"message":str(result.get("message","Nenhuma entrega confirmada."))[:300]})
            return
        if path!="/api/likes": return super().do_POST()
        if os.environ.get("FF_LIKES_SEND_ENABLED")!="1":
            self.json_reply({"error":"Envios pausados: o último teste confirmou 0 likes adicionados. O servidor respondeu HTTP 200, mas o contador não aumentou."},503); return
        session=self.session()
        if not session: self.json_reply({"error":"Entre com a senha do site."},401); return
        if not hmac.compare_digest(session["csrf"],self.headers.get("X-CSRF-Token","")):
            self.json_reply({"error":"Sessão inválida. Atualize a página."},403); return
        values=self.body()
        if not values: self.json_reply({"error":"Dados inválidos."},400); return
        uid=str(values.get("uid","")).strip()
        mode=str(values.get("mode","")).strip()
        try: quantity=int(values.get("quantity"))
        except (ValueError,TypeError): self.json_reply({"error":"Quantidade inválida."},400); return
        if mode=="daily":
            self.json_reply({"error":"Agendamento diário automático não está disponível sem um serviço de execução contínua. Use Só hoje."},400); return
        if not (os.environ.get("FF_FREE_API_URL","") and os.environ.get("FF_FREE_API_KEY","")):
            self.json_reply({"error":"A API gratuita ainda não está conectada."},503);return
        with MUTEX:
            now=time.monotonic()
            if now-SEND_LIMIT.get(id(session),0)<12:
                self.json_reply({"error":"Aguarde 12 segundos entre tentativas."},429);return
            SEND_LIMIT[id(session)]=now
        try:
            data=provider_request(uid,quantity,mode)
        except ValueError as exc:
            self.json_reply({"error":str(exc)},400);return
        self.json_reply(data,status=200 if data.get("ok") else 502)

if __name__=="__main__":
    if not (os.environ.get("BIO_PASSWORD_HASH") and os.environ.get("BIO_PASSWORD_SALT")):
        raise SystemExit("Configure BIO_PASSWORD_HASH e BIO_PASSWORD_SALT.")
    host=os.environ.get("HOST","0.0.0.0")
    port=int(os.environ.get("PORT","10000"))
    server=ThreadingHTTPServer((host,port),LikesHandler)
    print("Pulse FF privado iniciado; autenticação obrigatória.",flush=True)
    try: server.serve_forever()
    except KeyboardInterrupt: server.server_close()
