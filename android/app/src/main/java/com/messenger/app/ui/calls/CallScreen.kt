package com.messenger.app.ui.calls

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.WebRtcManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CallScreen(callId:Int, isOutgoing:Boolean, isVideo:Boolean, peerName:String, api:ApiService, socket:SocketManager, onHangup:()->Unit){
    val ctx=LocalContext.current
    var status by remember{ mutableStateOf(if(isOutgoing) "Вызов..." else "Входящий...") }
    var durationSec by remember{ mutableStateOf(0) }
    var micOn by remember{ mutableStateOf(true) }
    var camOn by remember{ mutableStateOf(isVideo) }
    val scope=rememberCoroutineScope()
    val micPerm = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    val camPerm = rememberPermissionState(Manifest.permission.CAMERA)
    val webrtc = remember{ WebRtcManager(ctx, socket) }

    LaunchedEffect(Unit){
        if(!micPerm.status.isGranted) micPerm.launchPermissionRequest()
        if(isVideo && !camPerm.status.isGranted) camPerm.launchPermissionRequest()
        // подписаться на события
        launch{ socket.callAccepted.collect{ status="Разговор" } }
        launch{ socket.callEnded.collect{ status="Завершён"; onHangup() } }
        launch{ socket.callAnswer.collect{ ans -> webrtc.handleAnswer(ans.sdp) } }
        launch{ socket.callIce.collect{ ice -> webrtc.handleIce(ice.candidate, ice.sdpMid, ice.idx) } }
        // если исходящий — создать offer
        if(isOutgoing){
            webrtc.initCall(0, callId, isVideo)
            webrtc.createOffer{ /* offer шлётся внутри */ }
        }
    }
    LaunchedEffect(status){
        if(status=="Разговор") {
            while(true){ kotlinx.coroutines.delay(1000); durationSec++ }
        }
    }

    Box(modifier=Modifier.fillMaxSize().background(Color(0xFF0E1621)), contentAlignment=Alignment.Center){
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            Text(peerName, color=Color.White, style=MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(status, color=Color.White.copy(0.8f))
            if(status=="Разговор") Text(String.format("%02d:%02d", durationSec/60, durationSec%60), color=Color.White, style=MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            if(isVideo){
                Box(modifier=Modifier.size(240.dp, 340.dp).clip(MaterialTheme.shapes.medium).background(Color.Black), contentAlignment=Alignment.Center){
                    Text("📹 Видео (WebRTC SurfaceViewRenderer)", color=Color.White)
                }
            } else {
                Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primary, modifier=Modifier.size(120.dp)){
                    Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Person, null, tint=Color.White, modifier=Modifier.size(64.dp)) }
                }
            }
            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(16.dp)){
                FilledIconButton(onClick={ micOn=!micOn; webrtc.toggleMute(!micOn) }, modifier=Modifier.size(64.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(micOn) Color(0xFF2AABEE) else Color.Gray)){
                    Icon(if(micOn) Icons.Default.Mic else Icons.Default.MicOff, null, tint=Color.White)
                }
                FilledIconButton(onClick={ scope.launch{ try{ api.hangupCall(callId) } catch(_:Exception){}; webrtc.hangup(); onHangup() } }, modifier=Modifier.size(72.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.Red)){
                    Icon(Icons.Default.CallEnd, null, tint=Color.White)
                }
                FilledIconButton(onClick={ camOn=!camOn }, modifier=Modifier.size(64.dp)){
                    Icon(if(camOn) Icons.Default.Videocam else Icons.Default.VideocamOff, null)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("WebRTC STUN google • сигналинг socket.io • запись не ведётся", color=Color.White.copy(0.6f), style=MaterialTheme.typography.labelSmall)
        }
    }
}
