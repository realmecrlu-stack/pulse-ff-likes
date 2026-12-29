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
DEFAULT_BIO=("O SENHOR Deus diz: Castigarei o mundo por suas maldades e os perversos por seus pecados.\n"
"Acabarei com o orgulho dos vaidosos e humilharei os violentos.\n"
"No dia da minha ira, os céus tremerão e a terra sairá do seu lugar. (Isaías 13:11-13)")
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

def send_to_game(token,text):
    """Unauthenticated API implementation based on published community research.
    This does not prove that any over-limit signature will persist on the account.
    """
    if not JWT_RE.fullmatch(token) or len(token)>8192:
        raise ValueError("Token JWT inválido. Confira o token da sua conta.")
    if not (1 <= len(text) <= MAX_CHARS) or text.count("\n")+1>MAX_LINES:
        raise ValueError("Máximo de 300 caracteres e 3 linhas.")
    payload=encrypt(encode_bio(text))
    req=Request(ENDPOINT,data=payload,method="POST",headers={
        "Authorization":"Bearer "+token,
        "Content-Type":"application/x-www-form-urlencoded",
        "X-Unity-Version":"2018.4.11f1",
        "X-GA":"v1 1",
        "ReleaseVersion":os.environ.get("FF_RELEASE","OB55"),
        "User-Agent":"Dalvik/2.1.0 (Linux; U; Android 11; SM-A305F Build/RP1A.200720.012)"
    })
    try:
        with urlopen(req,timeout=15) as r:
            status=r.status
    except HTTPError as e:
        status=e.code
    except (URLError,TimeoutError,OSError):
        return {"status":"network_error","message":"Falha de conexão com o servidor do jogo. Nada foi confirmado."}
    if status==200:
        return {"status":"unverified","http":status,"message":
            "Servidor respondeu HTTP 200. Abra seu perfil no Free Fire MAX para conferir. "
            "Essa resposta NÃO confirma que uma bio maior que 50 caracteres foi gravada."}
    return {"status":"rejected","http":status,"message":
        f"O servidor não confirmou a alteração (HTTP {status}). O token, protocolo ou limite pode ter mudado."}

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
            if not isinstance(token,str) or not isinstance(bio,str):
                self.json_reply({"error":"Token e frase obrigatórios."},400); return
            with MUTEX:
                last=SEND_LIMIT.get(id(session),0)
                now=time.monotonic()
                if now-last<8:
                    self.json_reply({"error":"Aguarde alguns segundos entre os envios."},429); return
                SEND_LIMIT[id(session)]=now
            try:
                result=send_to_game(token.strip(),bio)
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

if __name__=="__main__":
    if not (os.environ.get("BIO_PASSWORD_HASH") and os.environ.get("BIO_PASSWORD_SALT")):
        raise SystemExit("Configure BIO_PASSWORD_HASH e BIO_PASSWORD_SALT.")
    host=os.environ.get("HOST","0.0.0.0")
    port=int(os.environ.get("PORT","10000"))
    server=ThreadingHTTPServer((host,port),Handler)
    print("Bio MAX privada iniciada; autenticação obrigatória.",flush=True)
    try: server.serve_forever()
    except KeyboardInterrupt: server.server_close()
