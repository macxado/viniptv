// Imitación de las APIs de Samsung (AVPlay, red, descargas) para ver la app en un navegador.
(function(){
 var st='NONE',L={},url,pos=0,dur=0,iv,props={},calls=window.__calls=[],obj;
 window.__av={st:function(){return st},props:function(){return props},url:function(){return url},emit:function(k,a,b){L[k]&&L[k](a,b)},bad:[]};
 function need(){var ok=[].slice.call(arguments);if(ok.indexOf(st)<0){var e=new Error('estado '+st);e.name='InvalidStateError';window.__av.bad.push(new Error().stack.split('\n')[2]+' en '+st);throw e}}
 var pic=function(on){var o=document.getElementById('av');if(o)o.style.background='';var v=document.getElementById('video');v.style.background='';if(o&&on){o.style.display='block';if(!v.im){v.im=document.createElement('div');v.appendChild(v.im)}var R=window.__rect||[0,0,1920,1080];v.im.style.cssText='position:absolute;left:'+(o.offsetLeft+R[0])+'px;top:'+(o.offsetTop+R[1])+'px;width:'+R[2]+'px;height:'+R[3]+'px;background:linear-gradient(160deg,#3c6e8f,#5c5a7a 55%,#c08a64)'}else if(v.im)v.im.style.background='#000'};
 var T=window.__T={fail:{},mode:'hls'};
 window.webapis={network:{getActiveConnectionType:function(){return T.eth?3:1},getIp:function(){return '192.168.1.40'}},appcommon:{AppCommonScreenSaverState:{SCREEN_SAVER_OFF:0,SCREEN_SAVER_ON:1},setScreenSaver:function(s){calls.push(['saver',s])}},productinfo:{isUdPanelSupported:function(){return true}},
 avplay:{getState:function(){return st},
  open:function(u){need('NONE','IDLE');url=u;st='IDLE';props={};pos=0;calls.push(['open',u])},
  close:function(){need('NONE','IDLE','READY','PLAYING','PAUSED');clearInterval(iv);st='NONE';pic(0)},
  stop:function(){need('NONE','IDLE','READY','PLAYING','PAUSED');clearInterval(iv);st='IDLE';pic(0)},
  setListener:function(l){L=l},setStreamingProperty:function(k,v){need('IDLE');props[k]=v;calls.push(['prop',k,v])},
  setBufferingParam:function(a,b,c){need('IDLE');props[a]=c},setDisplayRect:function(a,b,c,d){need('IDLE','READY','PLAYING','PAUSED');window.__rect=[a,b,c,d];if(st=='PLAYING')setTimeout(function(){pic(1)},0)},setDisplayMethod:function(m){need('IDLE','READY','PLAYING','PAUSED');props.mode=m},
  prepareAsync:function(ok,ko){need('IDLE');var u=url,x=new XMLHttpRequest;setTimeout(function(){if(u!==url||st!='IDLE')return;for(var k in T.fail)if(u.indexOf(k)>=0){ko({name:T.fail[k]});return}st='READY';dur=/live|hls/.test(u)?0:/movie/.test(u)?6720000:2700000;L.onbufferingstart();L.onbufferingcomplete();ok()},120)},
  play:function(){need('READY','PLAYING','PAUSED');st='PLAYING';pic(1);clearInterval(iv);iv=setInterval(function(){if(st=='PLAYING'){pos+=500;L.oncurrentplaytime(pos)}},500)},
  pause:function(){need('PLAYING','PAUSED');st='PAUSED'},
  seekTo:function(t,ok){need('IDLE','READY','PLAYING','PAUSED');calls.push(['seek',t]);setTimeout(function(){pos=t;ok&&ok()},50)},
  getCurrentTime:function(){return pos},getDuration:function(){return dur},setSpeed:function(){},
  getStreamingProperty:function(k){need('READY','PLAYING','PAUSED');return k=='CURRENT_BANDWIDTH'?'24300000':''},getTotalTrackInfo:function(){need('READY','PLAYING','PAUSED');return[{index:0,type:'VIDEO',extra_info:'{"fourCC":"H264","Width":"1920","Height":"1080"}'},{index:1,type:'AUDIO',extra_info:'{"language":"spa","channels":"2","fourCC":"AACL"}'},{index:2,type:'AUDIO',extra_info:'{"language":"eng","channels":"6","fourCC":"AC-3"}'},{index:3,type:'TEXT',extra_info:'{"track_lang":"spa"}'}]},
  getCurrentStreamInfo:function(){return[{index:0,type:'VIDEO',extra_info:'{"fourCC":"H264","Width":"1920","Height":"1080"}'},{index:T.au||1,type:'AUDIO',extra_info:'{}'}]},
  setSelectTrack:function(k,i){need('PLAYING','PAUSED');calls.push(['track',k,i]);if(k=='AUDIO')T.au=i},setSilentSubtitle:function(b){need('IDLE','READY','PLAYING','PAUSED');calls.push(['silent',b])}}};
 // El gestor de descargas y el User-Agent los resuelve el proceso principal de Electron
 window.tizen={tvinputdevice:{registerKey:function(){}},application:{getCurrentApplication:function(){return{appInfo:{packageId:'FaroIptv01'},exit:function(){calls.push(['exit'])}}},launchAppControl:function(c,id,ok,ko){calls.push(['launch',c.op,id]);if(T.noSvc)return setTimeout(function(){ko({name:'NotFoundError',message:'no existe'})},50);window.__svc();setTimeout(ok,80)}},ApplicationControl:function(op){this.op=op},
  websetting:{setUserAgentString:function(u,ok,ko){if(T.noWeb){ko({name:'NotSupportedError'});return}window.__ua(u);setTimeout(ok,60)}},
  DownloadRequest:function(u,d,n,t,h){this.url=u;this.d=d;this.h=h},
  download:{start:function(r,cb){calls.push(['dl',r.url,r.h]);if(r.d!='wgt-private-tmp')throw new Error('x');window.__dl(r.url,r.h,function(buf,err){if(err)return cb.onfailed(1,{name:err});window.__file=buf;cb.oncompleted(1,'wgt-private-tmp/x')});return 1}},
  filesystem:{resolve:function(p,ok){ok({fileSize:window.__file.length,fullPath:p,parent:{deleteFile:function(p){calls.push(['rm',p])}},openStream:function(m,cb){var s={position:0,eof:false,readBytes:function(n){var a=window.__file.slice(s.position,s.position+n);s.position+=a.length;s.eof=s.position>=window.__file.length;return a},close:function(){}};cb(s)}})}}};
})();
