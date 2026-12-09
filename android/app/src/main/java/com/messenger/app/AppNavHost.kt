package com.messenger.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.local.PushManager
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.ui.auth.AuthScreen
import com.messenger.app.ui.bots.BotsScreen
import com.messenger.app.ui.calls.CallScreen
import com.messenger.app.ui.calls.SfuCallScreen
import com.messenger.app.ui.chat.ChatScreen
import com.messenger.app.ui.chats.ChatsScreen
import com.messenger.app.ui.folders.FoldersScreen
import com.messenger.app.ui.reports.ReportsScreen
import com.messenger.app.ui.subscription.SubscriptionScreen
import com.messenger.app.ui.verification.VerificationScreen
import kotlinx.coroutines.launch

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val session = remember { SessionManager(ctx) }
    val crypto = remember { CryptoManager(ctx) }
    val api = remember { ApiFactory.create(session) }
    val socket = remember { SocketManager(session) }
    val scope = rememberCoroutineScope()

    var start by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        start = if (session.isLoggedIn()) "chats" else "auth"
        if (start == "chats") {
            socket.connect()
            try { PushManager.register(api) } catch (_: Exception) {}
        }
    }
    if (start == null) return

    // глобальный слушатель входящих звонков — показываем уведомление/переход
    LaunchedEffect(Unit){
        launch { socket.callIncoming.collect { call -> nav.navigate("call/${call.id}/0/${call.type=='video'}") } }
    }

    NavHost(navController = nav, startDestination = start!!) {
        composable("auth") {
            AuthScreen(api = api, onLoggedIn = { token, userId ->
                scope.launch {
                    session.save(token, userId)
                    socket.connect()
                    try { PushManager.register(api) } catch (_:Exception){}
                    try { val pub=crypto.publicKey(); api.uploadPublicKey(mapOf("publicKey" to pub)) } catch(_:Exception){}
                    nav.navigate("chats") { popUpTo("auth"){inclusive=true} }
                }
            })
        }
        composable("chats") {
            ChatsScreen(api=api, socket=socket, session=session,
                onOpenChat={ id-> nav.navigate("chat/$id") },
                onOpenFolders={ nav.navigate("folders") },
                onOpenBots={ nav.navigate("bots") },
                onOpenPremium={ nav.navigate("premium") },
                onOpenReports={ nav.navigate("reports") },
                onOpenVerification={ nav.navigate("verification") },
                onLogout={ scope.launch{ session.clear(); socket.disconnect(); nav.navigate("auth"){popUpTo("chats"){inclusive=true}} } })
        }
        composable("chat/{chatId}", arguments=listOf(navArgument("chatId"){type=NavType.IntType})){ bs->
            val id=bs.arguments!!.getInt("chatId")
            ChatScreen(chatId=id, api=api, socket=socket, crypto=crypto,
                onBack={ nav.popBackStack() },
                onCall={ chatId, peerId, isVideo ->
                    scope.launch{
                        try{
                            val call = api.createCall(mapOf("calleeId" to peerId, "chatId" to chatId, "type" to if(isVideo) "video" else "voice"))
                            nav.navigate("call/${call.id}/1/$isVideo")
                        } catch(_:Exception){}
                    }
                })
        }
        composable("folders"){ FoldersScreen(api=api, onBack={ nav.popBackStack() }) }
        composable("bots"){ BotsScreen(api=api, onBack={ nav.popBackStack() }) }
        composable("call/{callId}/{outgoing}/{video}", arguments=listOf(navArgument("callId"){type=NavType.IntType}, navArgument("outgoing"){type=NavType.IntType}, navArgument("video"){type=NavType.BoolType})){ bs->
            val cid=bs.arguments!!.getInt("callId")
            val out=bs.arguments!!.getInt("outgoing")==1
            val vid=bs.arguments!!.getBoolean("video")
            CallScreen(callId=cid, isOutgoing=out, isVideo=vid, peerName="Звонок #$cid", api=api, socket=socket, onHangup={ nav.popBackStack() })
        }
        composable("premium"){ SubscriptionScreen(api=api, onBack={ nav.popBackStack() }) }
        composable("reports"){ ReportsScreen(api=api, onBack={ nav.popBackStack() }) }
        composable("verification"){ VerificationScreen(api=api, onBack={ nav.popBackStack() }) }
        composable("sfu/{roomId}", arguments=listOf(navArgument("roomId"){type=NavType.IntType})){ bs->
            val rid=bs.arguments!!.getInt("roomId")
            SfuCallScreen(roomId=rid, chatId=rid, api=api, socket=socket, onLeave={ nav.popBackStack() })
        }
    }
}
