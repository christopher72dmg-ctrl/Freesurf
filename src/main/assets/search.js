(function FreeSurf(excluded, test) {
  'use strict';
  function hostOf(u) {
    return u.hostname.toLowerCase().replace(/^www\./,'').replace(/\.$/,'');
  }
  function destination(link) {
    try {
      let u = new URL(link,'https://html.duckduckgo.com/');
      if (/(^|\.)duckduckgo\.com$/.test(u.hostname)) {
        if (!/^\/l\/?$/.test(u.pathname)) return null;
        u = new URL(u.searchParams.get('uddg'));
      }
      if (!/^https?:$/.test(u.protocol) || u.username || u.password ||
          /(^|\.)(duckduckgo\.com|doubleclick\.net|googleadservices\.com)$/.test(u.hostname)) return null;
      return u;
    } catch (e) { return null; }
  }
  function key(u) {
    const args = new URLSearchParams(u.search);
    Array.from(args.keys()).forEach(k=>{
      if (/^(utm_.*|fbclid|gclid|msclkid)$/i.test(k)) args.delete(k);
    });
    args.sort();
    return hostOf(u)+u.port+'|'+u.pathname.replace(/\/$/,'')+'?'+args;
  }
  function commercial(r) {
    const h=hostOf(r.url);
    return /(^|\.)(amazon|ebay|walmart|etsy|aliexpress|alibaba|temu|bestbuy|kijiji|wayfair|newegg|homedepot|canadiantire|target|dhgate|rakuten|mercari|shopify|myshopify|banggood|costco|shein|shopping|redbubble)\.(com|ca|net|org|co\.uk|com\.au|co\.jp|[a-z]{2})$/.test(h)
      || /^(shop|store|deals|checkout)\./.test(h)
      || /\/(products?|shop|cart|checkout|buy|shopping|marketplace|itm|store)(\/|$)/i.test(r.url.pathname)
      || /\b(add to (cart|basket)|free shipping|buy now|shop now|for sale|in stock|order online|best prices?)\b|[$£€]\s?\d/i.test(r.title+' '+r.info);
  }
  function rank(rows, shopping) {
    const seen=new Set();
    return rows.filter(r=>{
      if (!r.url || !r.title) return false;
      const h=hostOf(r.url), id=key(r.url);
      if (excluded.some(d=>h===d || h.endsWith('.'+d)) ||
          (!shopping && commercial(r)) || seen.has(id)) return false;
      seen.add(id);
      r.score=shopping?0:Number(/\.pdf$/i.test(r.url.pathname))+
        Number(/\b(forum|forums|club|manual|schematic|build log|tutorial|handbook|university|wiki)\b/i.test(h+' '+r.title))+
        Number(/\.(edu|gov|ac\.uk)$/.test(h));
      return true;
    }).sort((a,b)=>b.score-a.score || a.order-b.order);
  }
  if(test) return {rank,destination};
  if(document.getElementById('fs-results') || document.querySelector('#challenge-form,.anomaly-modal'))return;
  const original=Array.from(document.querySelectorAll('.result'));
  if(!original.length || !document.querySelector('.result__a'))return;
  const rows=[];
  original.forEach((el,order)=>{
    const a=el.querySelector('a.result__a');
    if(!a || el.matches('.result--ad,.result--sponsored,[data-ad]') ||
       el.querySelector('.result__badge,.badge--ad,[data-ad]'))return;
    const snippet=el.querySelector('.result__snippet');
    rows.push({url:destination(a.href),title:a.textContent.trim(),info:snippet?snippet.textContent.trim():'',order});
  });
  const forms=Array.from(document.forms).filter(f=>f.querySelector('input[name="s"]') &&
    f.querySelector('input[type=submit],button[type=submit]') && new URL(f.action).origin===location.origin);
  const page=document.createElement('main');
  page.id='fs-results';
  const style=document.createElement('style');
  style.textContent='html,body{background:#101b24!important;color:#d7e5ea!important;margin:0!important}'+
    '#fs-results{font:16px/1.4 sans-serif;max-width:750px;margin:auto;padding:14px;overflow-wrap:anywhere;text-align:left}'+
    '#fs-results h2{font:bold 20px monospace;color:#ffbe58;margin:4px 0 10px}'+
    '#fs-results a{display:block;color:#83f4dd;font-size:18px;text-decoration:none}'+
    '#fs-results small{display:block;color:#b4c9d5;font-size:13px}'+
    '#fs-results article{border-top:1px solid #365162;padding:13px 0}'+
    '#fs-results button,#fs-results input[type=submit],#fs-results .hide{display:inline-block;background:#223846;color:#ffcf82;border:0;border-radius:4px;font-size:14px;padding:10px;margin:4px 5px 4px 0;cursor:pointer}'+
    '#fs-results form{display:inline-block}#fs-results :focus{outline:2px solid #ffbe58}';
  function add(parent,tag,value){
    const el=document.createElement(tag);
    el.textContent=value;
    parent.appendChild(el);
    return el;
  }
  const q=document.querySelector('input[name=q]');
  add(page,'h2','FreeSurf  /  '+(q?q.value:'Search'));
  const dig=add(page,'button','Deep Dig');
  const toggle=add(page,'button','Include shopping');
  const options=add(page,'div','');
  options.hidden=true;
  dig.onclick=()=>{options.hidden=!options.hidden;};
  const query=(q && q.value)||new URLSearchParams(location.search).get('q')||'';
  const modes=[['Personal sites','"my homepage" OR "my projects" OR "my blog"'],
    ['Forums','intitle:forum OR inurl:forums'],['Link pages','"useful links" OR "links page"'],
    ['PDFs','filetype:pdf']];
  if(query) modes.forEach(([label,terms])=>{
    const link=add(options,'a',label);
    link.className='hide';
    link.href='https://html.duckduckgo.com/html/?q='+encodeURIComponent(query+' '+(terms.includes(' OR ')?'('+terms+')':terms));
  });
  const variety=add(options,'button','One per site');
  let unique=false;
  variety.onclick=()=>{
    unique=!unique;
    variety.textContent=unique?'Show all sites and links':'One per site';
    render(0);
  };
  const stats=add(page,'small','');
  const body=add(page,'section','');
  const nav=add(page,'footer','');
  const size=8;
  let shopping=false;
  function render(n){
    const hosts=new Set();
    const list=rank(rows,shopping).filter(r=>{
      const host=hostOf(r.url);
      if(unique && hosts.has(host))return false;
      hosts.add(host);
      return true;
    });
    body.textContent='';nav.textContent='';
    stats.textContent=list.length+' shown · '+(original.length-list.length)+' filtered · via DuckDuckGo';
    if(!list.length)add(body,'p','No matching links in this batch. Try another query or the next batch.');
    list.slice(n*size,n*size+size).forEach((r,i)=>{
      const card=add(body,'article','');
      add(card,'a',(n*size+i+1)+'. '+r.title).href=r.url.href;
      add(card,'small',r.url.href);
      add(card,'div',r.info);
      const hide=add(card,'a','Hide '+hostOf(r.url));
      hide.className='hide';
      hide.href='freesurf://hide/'+encodeURIComponent(hostOf(r.url));
    });
    for(let i=0;i*size<list.length;i++){
      const b=add(nav,'button',i===n?'[ '+(i+1)+' ]':String(i+1));
      b.onclick=()=>{render(i);window.scrollTo(0,0);};
    }
    forms.forEach(f=>nav.appendChild(f));
  }
  toggle.onclick=()=>{
    shopping=!shopping;
    toggle.textContent=shopping?'Hide shopping':'Include shopping';
    render(0);
  };
  window.fsExclude=function(domain){excluded.push(domain);render(0);};
  render(0);
  document.head.appendChild(style);
  document.body.textContent='';
  document.body.appendChild(page);
})
