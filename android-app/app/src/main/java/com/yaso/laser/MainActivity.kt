package com.yaso.laser

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {
    private lateinit var web: WebView
    private val gameUrl = "https://yaso-laser.floot.app/"
    private val gameHost = "yaso-laser.floot.app"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.useWideViewPort = true
        web.settings.loadWithOverviewMode = true
        web.settings.textZoom = 100
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (Uri.parse(url).host == gameHost) view.evaluateJavascript(overlayJs, null)
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host ?: return false
                if (host == gameHost || host.endsWith(".floot.app")) return false
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url.toString())))
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val camera = PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    if (request.origin.host == gameHost && camera in request.resources && hasCamera()) {
                        request.grant(arrayOf(camera))
                    } else request.deny()
                }
            }
        }
        setContentView(web)
        if (hasCamera()) web.loadUrl(gameUrl)
        else requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun hasCamera(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 1) {
            if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) web.loadUrl(gameUrl)
            else finish()
        }
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private val overlayJs = """
(function(){
 if(window.__laser)return;window.__laser=true;
 var root=document.documentElement,box=null,stream=null,timer=null,ac=null,stop=null;
 function el(tag,css,parent,text){var e=document.createElement(tag);e.style.cssText=css;if(text)e.textContent=text;parent.appendChild(e);return e;}
 function btn(css,text,parent){return el('button','position:absolute;border:3px solid #fff;border-radius:40px;color:#fff;font-size:15px;'+css,parent,text);}
 var openBtn=el('button','position:fixed;left:12px;bottom:12px;z-index:2147483646;padding:12px 18px;border:0;border-radius:24px;background:#e11d48;color:#fff;font-size:16px;',root,'دخول المعركة');
 function sound(f,d){try{ac=ac||new (window.AudioContext||window.webkitAudioContext)();var o=ac.createOscillator(),g=ac.createGain(),t=ac.currentTime;o.type='sawtooth';o.frequency.setValueAtTime(f,t);o.frequency.exponentialRampToValueAtTime(60,t+d);g.gain.setValueAtTime(0.2,t);g.gain.exponentialRampToValueAtTime(0.001,t+d);o.connect(g);g.connect(ac.destination);o.start(t);o.stop(t+d);}catch(e){}}
 function close(){if(stop)stop();if(stream)stream.getTracks().forEach(function(t){t.stop();});stream=null;clearInterval(timer);if(box)box.remove();box=null;openBtn.style.display='block';}
 function open(){
  if(box)return;openBtn.style.display='none';
  box=el('div','position:fixed;left:0;top:0;right:0;bottom:0;z-index:2147483647;background:#000;overflow:hidden;touch-action:none;user-select:none;',root);
  var v=el('video','position:absolute;width:100%;height:100%;object-fit:cover;left:0;top:0;',box);v.muted=true;v.autoplay=true;v.setAttribute('playsinline','');
  var layer=el('div','position:absolute;left:0;top:0;width:100%;height:100%;',box);
  var flash=el('div','position:absolute;left:0;top:0;width:100%;height:100%;background:red;opacity:0;pointer-events:none;',box);
  el('div','position:absolute;left:50%;top:50%;width:36px;height:36px;margin:-20px 0 0 -20px;border:2px solid #22d3ee;border-radius:50%;pointer-events:none;',box);
  var gun=el('div','position:absolute;right:16%;bottom:-4%;width:34%;max-width:340px;pointer-events:none;transition:transform .08s;',box);
  var hud=el('div','position:absolute;left:12px;top:10px;color:#fff;font-size:16px;text-shadow:0 0 4px #000;pointer-events:none;',box);
  var msg=el('div','position:absolute;left:0;right:0;top:22%;text-align:center;color:#fff;font-size:24px;text-shadow:0 0 6px #000;pointer-events:none;',box);
  var fire=btn('right:16px;bottom:20px;width:96px;height:96px;background:#e11d48;','اضرب',box);
  var reload=btn('right:124px;bottom:20px;width:70px;height:70px;background:#0f766e;','عمّر',box);
  var swap=btn('left:16px;bottom:20px;padding:12px 18px;background:#1d4ed8;','',box);
  var bomb=btn('left:16px;bottom:84px;padding:12px 18px;background:#a16207;','',box);
  var exit=btn('right:12px;top:10px;padding:6px 14px;background:rgba(0,0,0,.6);','رجوع',box);
  var guns=[{n:'مسدس',max:15,dmg:1,gap:250,color:'#22d3ee',len:200},{n:'رشاش',max:40,dmg:1,gap:110,color:'#a3e635',len:250},{n:'قناص',max:5,dmg:5,gap:900,color:'#f472b6',len:290}];
  guns.forEach(function(g){g.ammo=g.max;});
  var gi=0,busy=false,last=0,hp=100,score=0,wave=0,bombs=3,drones=[],over=false,yaw=0,pitch=0,sensed=false,held=null;
  function draw(){var g=guns[gi];gun.innerHTML='<svg viewBox="0 0 300 180" width="100%"><path d="M'+(300-g.len)+' 45H235L285 65V105H215L205 180H150L165 110H'+(300-g.len)+'Z" fill="#334155" stroke="#94a3b8" stroke-width="4"/><rect x="90" y="50" width="120" height="14" rx="7" fill="'+g.color+'"/></svg>';swap.textContent='السلاح: '+g.n;}
  function show(){var g=guns[gi];hud.textContent='الصحة '+hp+' | النقط '+score+' | الموجة '+wave+' | الطلقات '+(busy?'بيعمّر':g.ammo+'/'+g.max)+' | طيارات '+drones.length;bomb.textContent='قنبلة: '+bombs;}
  function say(t){msg.textContent=t;setTimeout(function(){if(msg.textContent===t)msg.textContent='';},1500);}
  function add(boss){var d={yaw:yaw+Math.random()*120-60,pitch:pitch+Math.random()*30-10,hp:boss?20+wave*2:1+Math.floor(wave/3),size:boss?150:70,boss:boss,t:Math.random()*6,next:Date.now()+2500+Math.random()*3000};
   d.e=el('div','position:absolute;text-align:center;color:#fff;font-size:13px;width:'+d.size+'px;',layer);
   d.e.innerHTML='<svg viewBox="0 0 100 60" width="100%"><path d="M10 15H40M60 15H90" stroke="#cbd5e1" stroke-width="6"/><ellipse cx="50" cy="32" rx="30" ry="18" fill="'+(boss?'#7f1d1d':'#475569')+'"/><circle cx="50" cy="32" r="8" fill="#f87171"/></svg><div></div>';drones.push(d);}
  function nextWave(){wave++;bombs=Math.min(3,bombs+1);say(wave%4===0?'الوحش جه!':'الموجة '+wave);if(wave%4===0)add(true);else for(var i=0;i<2+wave;i++)add(false);}
  function hit(d,n){d.hp-=n;if(d.hp>0)return;d.e.remove();drones.splice(drones.indexOf(d),1);score+=d.boss?100:10;sound(200,0.3);}
  function place(d){var w=box.clientWidth,p=w/65,dx=((d.yaw-yaw)%360+540)%360-180;d.x=w/2+dx*p;d.y=box.clientHeight/2-(d.pitch+Math.sin(d.t)*3-pitch)*p;d.e.style.left=(d.x-d.size/2)+'px';d.e.style.top=(d.y-d.size*0.3)+'px';d.e.style.display=Math.abs(dx)<60?'block':'none';}
  function shoot(){var g=guns[gi],now=Date.now();if(over||busy||now-last<g.gap)return;if(!g.ammo){say('عمّر!');return;}last=now;g.ammo--;sound(900,0.15);gun.style.transform='translate(12px,8px) rotate(4deg)';setTimeout(function(){if(!busy)gun.style.transform='none';},80);var w=box.clientWidth/2,h=box.clientHeight/2,t=drones.filter(function(d){return Math.hypot(d.x-w,d.y-h)<d.size*0.5;})[0];if(t)hit(t,g.dmg);show();}
  function loop(){if(over)return;var now=Date.now();if(held)shoot();if(!drones.length)nextWave();drones.forEach(function(d){d.t+=0.05;d.yaw+=Math.sin(d.t/2)*0.4;place(d);d.e.lastChild.textContent='❤ '+d.hp;if(now>d.next){d.next=now+3000+Math.random()*2500;hp=Math.max(0,hp-(d.boss?15:5));sound(150,0.25);flash.style.opacity=0.35;setTimeout(function(){flash.style.opacity=0;},150);}});show();if(!hp){over=true;msg.textContent='خسرت! النقط: '+score+' — دوس رجوع وادخل تاني';}}
  fire.onpointerdown=function(){shoot();held=gi===1?true:null;};fire.onpointerup=fire.onpointercancel=fire.onpointerleave=function(){held=null;};
  reload.onclick=function(){var g=guns[gi];if(busy||over||g.ammo===g.max)return;busy=true;gun.style.transform='translateY(45%)';show();setTimeout(function(){g.ammo=g.max;busy=false;gun.style.transform='none';},1200);};
  swap.onclick=function(){if(busy)return;held=null;gi=(gi+1)%3;draw();show();};
  bomb.onclick=function(){if(over||!bombs)return;bombs--;sound(300,0.6);drones.slice().forEach(function(d){if(Math.abs(d.x-box.clientWidth/2)<box.clientWidth/2)hit(d,5);});show();};
  exit.onclick=close;
  function turn(e){if(e.alpha===null)return;sensed=true;var r=Math.PI/180,a=e.alpha*r,b=e.beta*r,g=e.gamma*r;var x=-(Math.cos(a)*Math.sin(g)+Math.sin(a)*Math.sin(b)*Math.cos(g)),y=-(Math.sin(a)*Math.sin(g)-Math.cos(a)*Math.sin(b)*Math.cos(g)),z=-(Math.cos(b)*Math.cos(g));yaw=Math.atan2(x,y)/r;pitch=Math.asin(Math.max(-1,Math.min(1,z)))/r;}
  window.addEventListener('deviceorientation',turn);stop=function(){window.removeEventListener('deviceorientation',turn);};
  var px=null,py=0;layer.onpointerdown=function(e){px=e.clientX;py=e.clientY;};layer.onpointermove=function(e){if(px===null||sensed)return;yaw-=(e.clientX-px)*0.15;pitch+=(e.clientY-py)*0.15;px=e.clientX;py=e.clientY;};layer.onpointerup=function(){px=null;};
  draw();show();var mine=box;
  function start(){if(box===mine)timer=setInterval(loop,50);}
  if(!navigator.mediaDevices){say('الكاميرا مش مدعومة');start();return;}
  navigator.mediaDevices.getUserMedia({video:{facingMode:'environment'},audio:false}).then(function(s){if(box!==mine){s.getTracks().forEach(function(t){t.stop();});return;}stream=s;v.srcObject=s;v.play();start();}).catch(function(e){msg.textContent='الكاميرا ما فتحتش: '+e.name;});
 }
 openBtn.onclick=open;
})();
""".trimIndent()
}