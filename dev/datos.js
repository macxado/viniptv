// Panel IPTV inventado: canales, guía, películas y series de ejemplo.
var names=['Aurora Noticias','Balea TV','Costa Deportes FHD','Duna Cine','Estela Infantil','Faro Música','Galaxia Documentales','Horizonte 24h','Isla Cocina','Jara Naturaleza','Kilómetro Motor','Lúa Galega'];
var progs=['Informativo de la tarde','Puertos del norte','Tres hombres y un mapa','El taller','Grandes travesías: la ruta de los balleneros vascos en Terranova','Mercado central','Noche de estrenos','Documental: faros de la Costa da Morte'];
var b64=s=>Buffer.from(s).toString('base64');
function epgFor(id,from,n){var H=18e5,base=Math.floor(Date.now()/H)*H+from*H,o=[],t=base-(id%3)*6e5;for(var i=0;i<n;i++){var d=[H,2*H,H*1.5][(i+id)%3];o.push([t,t+d,progs[(Math.abs(i+from)+id)%progs.length]]);t+=d}return o}
function cats(p,l){return l.map((n,i)=>({category_id:String(p+i),category_name:n,parent_id:0}))}
var N=240;
var live=[];for(var i=0;i<N;i++)live.push({num:i+1,name:(i%25==24?'ES: ':'')+names[i%12]+(i>11?' '+Math.floor(i/12+1):''),stream_id:1000+i,stream_icon:i%3==0?'@@/logo/'+(i%12)+'.svg':'',epg_channel_id:'ch'+i+'.es',category_id:String(10+i%5),tv_archive:i%4==0?1:0,tv_archive_duration:i%4==0?'7':0});
var movies=[];for(i=0;i<140;i++)movies.push({num:i+1,name:['La última marea','Niebla en Fisterra','El relojero','Ciudad sin mapas','Verano del 89','Bajo el faro','Nueve días'][i%7]+(i>6?' '+(i/7+1|0):''),stream_id:5000+i,added:String(Math.floor(Date.now()/1000)-i*7200),stream_icon:'@@/poster/'+i+'.svg',rating:String(5+(i%5)),category_id:String(30+i%3),container_extension:'mkv'});
var series=[];for(i=0;i<30;i++)series.push({series_id:700+i,last_modified:String(Math.floor(Date.now()/1000)-i*9000),name:['Costa Norte','El Archivo','Guardianes del puerto'][i%3]+(i>2?' '+(i/3+1|0):''),cover:'@@/poster/'+(200+i)+'.svg',rating:'8.1',releaseDate:'2023-02-0'+(i%9+1),category_id:String(50+i%2)});
function m3u(){var s='#EXTM3U url-tvg="@@/guia.xml.gz"\n';for(var i=0;i<24;i++)s+='#EXTINF:-1 tvg-id="'+(i%6==5?'':'ch'+i+'.es')+'" tvg-logo="" group-title="'+(i%2?'Deportes, motor':'General')+'"'+(i%4==0?' catchup="shift" catchup-days="3"':'')+','+names[i%12]+(i>11?' 2':'')+'\n'+(i==1?'#EXTVLCOPT:http-user-agent=CanalUA/9\n':'')+'@@/hls/'+i+'/index.m3u8'+(i==2?'|User-Agent=PipeUA%2F1.0':'')+'\n';
 for(i=0;i<12;i++)s+='#EXTINF:-1 group-title="Cine",Película de prueba '+i+'\n@@/movie/u/p/'+i+'.mkv\n';
 for(i=1;i<=3;i++)for(var e=1;e<=5;e++)s+='#EXTINF:-1 group-title="Series ES",Costa Norte S0'+i+' E0'+e+' Título '+e+'\r\n@@/series/u/p/'+i+e+'.mp4\r\n';return s}
function st(t){var d=new Date(t);return d.toISOString().replace(/[-:T]/g,'').slice(0,14)+' +0000'}
function xml(){var s='<?xml version="1.0"?><tv>';for(var i=0;i<24;i++)s+='<channel id="ch'+i+'.es"><display-name lang="es">'+names[i%12]+(i>11?' 2':'')+'</display-name></channel>';for(i=0;i<24;i++)epgFor(i,-10,60).forEach(p=>{s+='<programme start="'+st(p[0])+'" stop="'+st(p[1])+'" channel="ch'+i+'.es"><title lang="es">'+p[2]+' &amp; más</title><desc><![CDATA[Descripción de <prueba>]]></desc></programme>\n'});return s+'</tv>'}

module.exports={live:live,movies:movies,series:series,cats:cats,epgFor:epgFor,b64:b64};
