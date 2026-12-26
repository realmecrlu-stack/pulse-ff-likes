import http from 'node:http';
import {readFile} from 'node:fs/promises';

const port = Number(process.env.PORT || 3000);
const cooldown = new Map();
const ok = (res, status, obj) => {
  res.writeHead(status, {'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'});
  res.end(JSON.stringify(obj));
};
const configured = () => Boolean(process.env.EMON_API_KEY?.trim() && process.env.SITE_ACCESS_TOKEN?.trim());
async function readJSON(req) {
  let raw = '';
  for await (const part of req) {
    raw += part.toString();
    if (raw.length > 2048) throw new Error('Solicitação muito grande.');
  }
  return JSON.parse(raw || '{}');
}
const n = value => {
  if (typeof value === 'number' && Number.isFinite(value) && value >= 0) return value;
  if (typeof value === 'string' && /^[0-9]+$/.test(value)) return Number(value);
  return null;
};
const first = (...values) => {
  for (const v of values) { const value = n(v); if (value !== null) return value; }
  return null;
};
async function sendLikes(req,res) {
  if (!configured()) return ok(res,503,{status:'unconfigured',message:'API ainda não está ativada no servidor.'});
  const token = req.headers['x-site-token'] || '';
  if (typeof token !== 'string' || token !== process.env.SITE_ACCESS_TOKEN) return ok(res,401,{status:'error',message:'Código de acesso incorreto.'});
  let body;
  try { body = await readJSON(req); }
  catch { return ok(res,400,{status:'error',message:'Dados inválidos.'}); }
  const uid = String(body.uid || '').trim();
  if (!/^[0-9]{6,15}$/.test(uid)) return ok(res,400,{status:'error',message:'Informe um UID válido, somente números.'});
  if ((body.region || 'BR') !== 'BR') return ok(res,400,{status:'error',message:'No momento, selecione o servidor BR.'});
  const ip = req.socket.remoteAddress || 'unknown';
  const key = ip + ':' + uid;
  const now = Date.now();
  if ((cooldown.get(key) || 0) > now) return ok(res,429,{status:'error',message:'Aguarde 60 segundos antes de tentar novamente.'});
  if (cooldown.size > 1000) { for (const [k,v] of cooldown) if (v < now) cooldown.delete(k); }
  cooldown.set(key, now+60000);
  const endpoint = new URL('https://api.freefirelike.com/like');
  endpoint.searchParams.set('key',process.env.EMON_API_KEY);
  endpoint.searchParams.set('uid',uid);
  endpoint.searchParams.set('like',process.env.EMON_LIKE_PACKAGE || '100');
  try {
    const response = await fetch(endpoint,{headers:{Accept:'application/json'},signal:AbortSignal.timeout(20000),redirect:'error'});
    const data = await response.json();
    if (!response.ok) return ok(res,502,{status:'error',message:'O provedor recusou a solicitação (HTTP '+response.status+').'});
    const before = first(data.LikesbeforeCommand,data.likes_before,data.before);
    const after = first(data.LikesafterCommand,data.likes_after,data.after);
    const claimed = first(data.LikesGivenByAPI,data.likes_added,data.likesAdded);
    const added = before !== null && after !== null ? Math.max(0,after-before) : claimed;
    const success = (data.status === 1 || data.status === '1' || data.success === true) && added !== null && added > 0;
    const nickname = typeof data.PlayerNickname === 'string' ? data.PlayerNickname.slice(0,70) : null;
    return ok(res,200,{
      status:success?'success':added===0?'no_likes':'unconfirmed',
      message:success?'A API informou likes enviados. Confira a contagem no jogo.':added===0?'A API não confirmou novos likes.':'A API respondeu, mas a entrega não foi confirmada.',
      uid, nickname, before, after, added:success?added:null
    });
  } catch {
    return ok(res,502,{status:'error',message:'Falha na comunicação com o provedor. Tente mais tarde.'});
  }
}
http.createServer(async (req,res) => {
  const path = (req.url || '/').split('?')[0];
  if (path === '/api/health' && req.method === 'GET') return ok(res,200,{ok:true,configured:configured(),provider:'EMON AXC',region:'BR'});
  if (path === '/api/likes' && req.method === 'POST') return sendLikes(req,res);
  if (path === '/' && (req.method === 'GET' || req.method === 'HEAD')) {
    try {
      const body = await readFile(new URL('./index.html',import.meta.url));
      res.writeHead(200,{'Content-Type':'text/html; charset=utf-8','Cache-Control':'public, max-age=60','X-Content-Type-Options':'nosniff'});
      return res.end(req.method === 'HEAD' ? undefined : body);
    } catch { return res.writeHead(500).end('Falha ao carregar o site.'); }
  }
  res.writeHead(404).end('Nao encontrado');
}).listen(port,'0.0.0.0',()=>console.log('PULSE FF iniciado na porta '+port));
