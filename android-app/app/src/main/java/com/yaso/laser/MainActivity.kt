package com.yaso.laser

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pendingCameraRequest: PermissionRequest? = null
    private val cameraRequestCode = 701

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.allowFileAccess = false
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                return if (url.host == "yaso-laser.floot.app" || url.host?.endsWith(".floot.app") == true) false
                else {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
                    true
                }
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url?.startsWith("https://yaso-laser.floot.app") == true) web.evaluateJavascript(cameraGameScript, null)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val allowed = request.origin.host == "yaso-laser.floot.app"
                    val wantsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (!allowed || !wantsCamera) request.deny()
                    else if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    else {
                        pendingCameraRequest = request
                        requestPermissions(arrayOf(Manifest.permission.CAMERA), cameraRequestCode)
                    }
                }
            }
        }
        setContentView(web)
        web.loadUrl("https://yaso-laser.floot.app/")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == cameraRequestCode) {
            val request = pendingCameraRequest
            pendingCameraRequest = null
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
                request?.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
            else request?.deny()
        }
    }

    private val cameraGameScript = """
      (function(){
        if(window.__yasoCameraPatch)return; window.__yasoCameraPatch=true;
        const css=document.createElement('style');
        css.textContent=`
          html,body{width:100%!important;height:100%!important;min-height:100%!important;overflow:hidden!important}
          .app{width:100vw!important;max-width:none!important;min-height:100dvh!important;height:100dvh!important;padding:0!important;margin:0!important}
          #gamePage.active{position:fixed!important;inset:0!important;z-index:999!important;width:100vw!important;height:100dvh!important;overflow:hidden!important;background:#020a17!important;padding:0!important;margin:0!important}
          #gamePage.active .game{position:absolute!important;inset:0!important;width:100%!important;height:100%!important;min-height:100%!important;border:0!important;border-radius:0!important;padding:12px!important;background:#061326!important}
          #gamePage.active .scene{position:relative!important;overflow:hidden!important}
          #yasoCameraFeed{position:absolute!important;inset:0!important;width:100%!important;height:100%!important;object-fit:cover!important;z-index:0!important;background:#061326!important}
          #gameScene .holo,#gameScene .cross,#gameScene .scope-ring,#gameScene .smoke-layer{z-index:2!important}
          #gamePage.active .game-top,#gamePage.active .game>div:last-child{position:relative!important;z-index:3!important}
          #gamePage.active .notice{display:none!important}
        `;
        document.head.appendChild(css);
        let cameraStream=null;
        async function startCamera(){
          if(cameraStream&&cameraStream.getVideoTracks().some(t=>t.readyState==='live'))return;
          if(!navigator.mediaDevices||!navigator.mediaDevices.getUserMedia){alert('الكاميرا غير متاحة. حدّث التطبيق واسمح باستخدام الكاميرا.');return;}
          try{
            cameraStream=await navigator.mediaDevices.getUserMedia({audio:false,video:{facingMode:{ideal:'environment'},width:{ideal:1280},height:{ideal:720}}});
            const scene=document.getElementById('gameScene'); if(!scene)return;
            let video=document.getElementById('yasoCameraFeed');
            if(!video){video=document.createElement('video');video.id='yasoCameraFeed';video.autoplay=true;video.muted=true;video.playsInline=true;scene.prepend(video);}
            video.srcObject=cameraStream; await video.play().catch(()=>{});
          }catch(e){console.warn('YASO camera error',e);alert('تعذر تشغيل الكاميرا. اسمح للتطبيق باستخدام الكاميرا ثم حاول مرة أخرى.');}
        }
        function stopCamera(){
          if(cameraStream)cameraStream.getTracks().forEach(t=>t.stop()); cameraStream=null;
          const video=document.getElementById('yasoCameraFeed');if(video)video.srcObject=null;
        }
        document.addEventListener('click',function(e){
          const start=e.target.closest&&e.target.closest('#startGame');if(start&&!start.disabled)startCamera();
          const exit=e.target.closest&&e.target.closest('#exitGame');if(exit)stopCamera();
        },true);
        document.addEventListener('visibilitychange',()=>{if(document.hidden)stopCamera();});
      })();
    """.trimIndent()

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}