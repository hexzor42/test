package com.messenger.app.ui.chat

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.local.VoicePlayer
import com.messenger.app.data.local.VoiceRecorder
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.InlineKeyboardDto
import com.messenger.app.data.remote.dto.MessageDto
import com.messenger.app.ui.chats.Avatar
import com.messenger.app.ui.components.VerifiedBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(chatId: Int, api: ApiService, socket: SocketManager, crypto: CryptoManager, onBack: () -> Unit, onCall: (chatId:Int, peerId:Int, isVideo:Boolean)->Unit = { _,_,_->}) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var detail by remember { mutableStateOf<com.messenger.app.data.remote.dto.ChatDetailDto?>(null) }
    var input by remember { mutableStateOf("") }
    var typingUser by remember { mutableStateOf<Int?>(null) }
    var replyTo by remember { mutableStateOf<MessageDto?>(null) }
    var editing by remember { mutableStateOf<MessageDto?>(null) }
    var showEmoji by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var reportMsg by remember { mutableStateOf<MessageDto?>(null) }
    var reportUserId by remember { mutableStateOf<Int?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var showForwardSheet by remember { mutableStateOf<MessageDto?>(null) }
    var forwardTarget by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val recorder = remember { VoiceRecorder(ctx) }
    val player = remember { VoicePlayer() }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var forwardMode by remember { mutableStateOf(false) }
    var selectedForForward by remember { mutableStateOf(setOf<Int>()) }

    suspend fun load(initial: Boolean = true) {
        try {
            detail = api.chatDetail(chatId)
            val first = api.messages(chatId, limit = 40)
            messages = if (initial) first else messages
            // E2E: расшифровать если чат зашифрован
            if (detail?.isEncrypted == true) {
                val key = crypto.getChatKey(chatId)
                if (key != null) messages = messages.map { m -> if (m.isEncrypted && m.text != null) try { m.copy(text = crypto.aesDecrypt(m.text, key)) } catch(_:Exception){m} else m }
            }
            if (first.isNotEmpty()) api.markRead(chatId, mapOf("lastId" to first.last().id))
            hasMore = first.size >= 40
        } catch (_: Exception) {}
    }
    LaunchedEffect(chatId) { load(); socket.joinChat(chatId) }
    LaunchedEffect(Unit) {
        launch { socket.newMessage.collect { raw ->
            if (raw.chatId != chatId) return@collect
            var m = raw
            if (detail?.isEncrypted == true && m.isEncrypted && m.text != null) {
                val key = crypto.getChatKey(chatId)
                if (key != null) try { m = m.copy(text = crypto.aesDecrypt(m.text, key)) } catch(_:Exception){}
            }
            messages = messages + m; try { api.markRead(chatId, mapOf("lastId" to m.id)) } catch(_:Exception){}
        }}
        launch { socket.updated.collect { u -> var m=u; if (detail?.isEncrypted==true && m.isEncrypted && m.text!=null) { val k=crypto.getChatKey(chatId); if(k!=null) try{m=m.copy(text=crypto.aesDecrypt(m.text,k))}catch(_:Exception){} }; messages = messages.map{ n -> if(n.id==m.id) m else n } } }
        launch { socket.deleted.collect { e -> if (e.chatId==chatId) messages = messages.map{ if(it.id==e.id) it.copy(deleted=true, text=null, fileUrl=null) else it } } }
        launch { socket.pinned.collect { e -> if(e.chatId==chatId) { detail = detail?.copy(pinnedMessageIds = if(e.pinned) detail!!.pinnedMessageIds + e.messageId else detail!!.pinnedMessageIds - e.messageId); messages = messages.map{ if(it.id==e.messageId) it.copy(isPinned=e.pinned) else it } } } }
        launch { socket.poll.collect { e -> messages = messages.map{ if(it.id==e.messageId) it.copy(poll=e.votes) else it } } }
        launch { socket.reaction.collect { upd -> var m=upd; if(detail?.isEncrypted==true && m.isEncrypted && m.text!=null){ val k=crypto.getChatKey(chatId); if(k!=null) try{m=m.copy(text=crypto.aesDecrypt(m.text,k))}catch(_:Exception){}}; messages = messages.map{ if(it.id==m.id) m else it } } }
        launch { socket.typing.collect { e -> if(e.chatId==chatId){ typingUser = if(e.isTyping) e.userId else null; if(e.isTyping){ delay(3000); typingUser=null } } } }
        launch { socket.chatUpdated.collect { if(it==chatId) detail = try{ api.chatDetail(chatId) } catch(_:Exception){ detail } } }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size-1) }
    LaunchedEffect(isRecording) { recordSec=0; while(isRecording){ delay(1000); recordSec++ } }

    // пагинация — тяга вверх
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex==0 && hasMore && !loadingMore && messages.isNotEmpty()) {
            loadingMore=true
            try {
                val before = messages.first().id
                val older = api.messages(chatId, before=before, limit=30)
                if (older.isNotEmpty()) {
                    val dec = if (detail?.isEncrypted==true) {
                        val k=crypto.getChatKey(chatId)
                        older.map{ m -> if(m.isEncrypted && m.text!=null && k!=null) try{ m.copy(text=crypto.aesDecrypt(m.text,k)) } catch(_:Exception){m} else m }
                    } else older
                    messages = dec + messages
                    hasMore = older.size >= 30
                } else hasMore=false
            } catch(_:Exception){} finally{ loadingMore=false }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri==null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.readBytes() ?: return@launch
                val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                val part = MultipartBody.Part.createFormData("file", "file_${System.currentTimeMillis()}", bytes.toRequestBody(mime.toMediaTypeOrNull()))
                val res = api.upload(part)
                val url = res["url"]!!
                val type = when { mime.startsWith("image") -> "image"; mime.startsWith("video")->"video"; mime.startsWith("audio")->"voice"; else->"file" }
                socket.sendMessage(chatId, text=null, type=type, fileUrl=url)
            } catch(_:Exception){}
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { g -> if(g){ try{ recorder.start(); isRecording=true } catch(_:Exception){} } }
    fun startRecord(){ permLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    fun stopRecord(cancel:Boolean){
        if(!isRecording) return; isRecording=false
        val (file, dur)=recorder.stop(cancel); if(cancel||file==null) return
        scope.launch{
            try{
                val part = MultipartBody.Part.createFormData("file", file.name, file.readBytes().toRequestBody("audio/mp4".toMediaTypeOrNull()))
                val res = api.upload(part)
                socket.sendMessage(chatId, text=null, type="voice", fileUrl=res["url"]!!, duration=dur)
            } catch(_:Exception){}
        }
    }
    var meId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit){ try{ meId = api.me().id } catch(_:Exception){} }
    var isTypingSent by remember { mutableStateOf(false) }
    LaunchedEffect(input){ if(input.isNotEmpty()&&!isTypingSent){ socket.sendTyping(chatId,true); isTypingSent=true }; if(input.isEmpty()&&isTypingSent){ socket.sendTyping(chatId,false); isTypingSent=false } }

    // поиск
    LaunchedEffect(searchQuery){
        if(searchQuery.length>=2){
            try{ searchResults = api.searchMessages(chatId, searchQuery) } catch(_:Exception){}
        } else searchResults = emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(url = ApiFactory.fileUrl(detail?.avatarUrl), fallback = (detail?.title?.take(1) ?: "C").uppercase(), size = 36)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(detail?.title ?: "Чат #$chatId", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                // галочка верификации у собеседника
                                val otherVerified = detail?.members?.firstOrNull{ it.id != meId }?.isVerified == true
                                val otherBadge = detail?.members?.firstOrNull{ it.id != meId }?.verifiedBadge ?: "blue"
                                if(otherVerified){ Spacer(Modifier.width(4.dp)); VerifiedBadge(badge=otherBadge, size=14.dp) }
                                if (detail?.isEncrypted==true) { Spacer(Modifier.width(6.dp)); Icon(Icons.Default.Lock, contentDescription="E2E", modifier=Modifier.size(14.dp), tint=Color(0xFF2AABEE)) }
                            }
                            Text(
                                when {
                                    typingUser!=null -> "печатает..."
                                    detail?.type=="direct" -> {
                                        val other = detail?.members?.firstOrNull{ it.id != detail?.ownerId } ?: detail?.members?.firstOrNull()
                                        if (other?.online==true) "в сети" else "был(а) недавно"
                                    }
                                    else -> "${detail?.members?.size ?: 0} участников" + (if(detail?.pinnedMessageIds?.isNotEmpty()==true) " • 📌 ${detail?.pinnedMessageIds?.size}" else "")
                                },
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = { IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack, null) } },
                actions = {
                    IconButton(onClick={
                        // SFU групповой звонок
                        scope.launch{
                            try{
                                val room = api.createSfuRoom(mapOf("chatId" to chatId, "title" to (detail?.title ?: "Групповой")))
                                // навигация через колбэк нельзя напрямую — используем socket + nav
                                Toast.makeText(ctx, "SFU комната ${room.id} создана", Toast.LENGTH_SHORT).show()
                            } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка SFU", Toast.LENGTH_SHORT).show() }
                        }
                    }){ Icon(Icons.Default.Group, contentDescription="SFU групповой") }
                    IconButton(onClick={
                        val peerId = detail?.members?.firstOrNull{ it.id != detail?.ownerId }?.id ?: detail?.members?.firstOrNull()?.id ?: 0
                        if(peerId!=0) onCall(chatId, peerId, false)
                    }){ Icon(Icons.Default.Call, contentDescription="Звонок") }
                    IconButton(onClick={
                        val peerId = detail?.members?.firstOrNull{ it.id != detail?.ownerId }?.id ?: detail?.members?.firstOrNull()?.id ?: 0
                        if(peerId!=0) onCall(chatId, peerId, true)
                    }){ Icon(Icons.Default.Videocam, contentDescription="Видео") }
                    if (forwardMode) {
                        TextButton(onClick={ forwardMode=false; selectedForForward=emptySet() }){ Text("Отмена") }
                        if(selectedForForward.isNotEmpty()){
                            IconButton(onClick={
                                // простой форвард: запросить targetChatId в диалоге
                                if (forwardTarget.isNotBlank()) {
                                    scope.launch{
                                        for(id in selectedForForward){
                                            try{ api.forwardMessage(id, mapOf("targetChatId" to forwardTarget.toInt())) } catch(_:Exception){}
                                        }
                                        forwardMode=false; selectedForForward=emptySet(); Toast.makeText(ctx,"Переслано",Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    // показать диалог ввода ID
                                    showForwardSheet = messages.firstOrNull{ it.id in selectedForForward }
                                }
                            }){ Icon(Icons.Default.Send, null) }
                        }
                    } else {
                        IconButton(onClick={
                            val pid = detail?.members?.firstOrNull{ it.id != meId }?.id
                            if(pid!=null) reportUserId = pid
                        }){ Icon(Icons.Default.Flag, contentDescription="Жалоба", tint=MaterialTheme.colorScheme.error) }
                        IconButton(onClick={ showSearch=!showSearch }){ Icon(Icons.Default.Search, null) }
                        IconButton(onClick={ filePicker.launch("*/*") }){ Icon(Icons.Default.AttachFile, null) }
                        IconButton(onClick={ showPollDialog=true }){ Icon(Icons.Default.Poll, contentDescription="Опрос") }
                        IconButton(onClick={
                            scope.launch{
                                val enabled = detail?.isEncrypted != true
                                try{
                                    if(enabled){
                                        // создать AES ключ и сохранить локально
                                        val aes = crypto.generateAesKey()
                                        crypto.saveChatKey(chatId, aes)
                                        // если direct — зашифровать ключ публичным ключом собеседника (демо: просто локально)
                                    }
                                    api.setEncrypted(chatId, mapOf("enabled" to enabled))
                                    detail = api.chatDetail(chatId)
                                    Toast.makeText(ctx, if(enabled) "🔒 E2E включено" else "🔓 E2E выключено", Toast.LENGTH_SHORT).show()
                                } catch(_:Exception){}
                            }
                        }){ Icon(if(detail?.isEncrypted==true) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription="E2E") }
                    }
                }
            )
        },
        bottomBar = {
            Column {
                if (showSearch) {
                    OutlinedTextField(value=searchQuery, onValueChange={ searchQuery=it }, placeholder={ Text("Поиск в чате...") }, leadingIcon={ Icon(Icons.Default.Search,null) },
                        trailingIcon={ IconButton(onClick={ showSearch=false; searchQuery="" }){ Icon(Icons.Default.Close,null)} }, modifier=Modifier.fillMaxWidth().padding(8.dp), singleLine=true)
                    if (searchResults.isNotEmpty()) {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max=160.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            items(searchResults, key={it.id}) { m ->
                                ListItem(headlineContent={ Text(m.text ?: m.type, maxLines=1) }, supportingContent={ Text(SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(m.createdAt))) },
                                    modifier=Modifier.combinedClickable(onClick={
                                        scope.launch{ listState.scrollToItem(messages.indexOfFirst{ it.id==m.id }.coerceAtLeast(0)) }
                                    }))
                                Divider()
                            }
                        }
                    }
                }
                if (editing != null) {
                    Surface(color=MaterialTheme.colorScheme.tertiaryContainer){
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment=Alignment.CenterVertically){
                            Icon(Icons.Default.Edit, null); Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)){ Text("Редактирование", style=MaterialTheme.typography.labelMedium); Text(editing!!.text ?: "", maxLines=1, style=MaterialTheme.typography.bodySmall) }
                            IconButton(onClick={ editing=null; input="" }){ Icon(Icons.Default.Close,null) }
                        }
                    }
                }
                if (replyTo != null) {
                    Surface(color=MaterialTheme.colorScheme.secondaryContainer){
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){ Text("Ответ на", style=MaterialTheme.typography.labelSmall); Text(replyTo!!.text ?: replyTo!!.type, maxLines=1, style=MaterialTheme.typography.bodySmall) }
                            IconButton(onClick={ replyTo=null }){ Icon(Icons.Default.Close,null) }
                        }
                    }
                }
                if (showEmoji) EmojiBar(onPick={ e -> input += e })
                if (isRecording) {
                    Surface(color=MaterialTheme.colorScheme.errorContainer, modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment=Alignment.CenterVertically){
                            Icon(Icons.Default.Mic,null, tint=MaterialTheme.colorScheme.error); Spacer(Modifier.width(8.dp))
                            Text("● ${recordSec/60}:${String.format("%02d",recordSec%60)}  отпустите для отправки", style=MaterialTheme.typography.bodyMedium, modifier=Modifier.weight(1f))
                            TextButton(onClick={ stopRecord(true) }){ Text("Отмена") }
                            Button(onClick={ stopRecord(false) }){ Text("Стоп") }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(8.dp).navigationBarsPadding(), verticalAlignment=Alignment.Bottom){
                        IconButton(onClick={ showEmoji=!showEmoji }){ Icon(Icons.Default.Mood,null) }
                        OutlinedTextField(
                            value=input, onValueChange={ input=it }, placeholder={ Text(if(editing!=null) "Новое сообщение..." else "Сообщение") },
                            modifier=Modifier.weight(1f), maxLines=5
                        )
                        Spacer(Modifier.width(8.dp))
                        if (input.isBlank() && editing==null) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primary)
                                .pointerInput(Unit){ detectTapGestures(onPress={ startRecord(); tryAwaitRelease(); stopRecord(false) }) }, contentAlignment=Alignment.Center){
                                Icon(Icons.Default.Mic, contentDescription="Удерживайте для голосового", tint=Color.White)
                            }
                        } else {
                            FilledIconButton(onClick={
                                val txt=input.trim(); if(txt.isEmpty()) return@FilledIconButton
                                scope.launch{
                                    if(editing!=null){
                                        try{
                                            if(editing!!.isEncrypted){
                                                val key=crypto.getChatKey(chatId)
                                                val enc = if(key!=null) crypto.aesEncrypt(txt,key) else txt
                                                api.editMessage(editing!!.id, mapOf("text" to enc))
                                            } else api.editMessage(editing!!.id, mapOf("text" to txt))
                                        } catch(_:Exception){}
                                        editing=null
                                    } else {
                                        var toSend = txt
                                        var encFlag=false
                                        if(detail?.isEncrypted==true){
                                            val key=crypto.getChatKey(chatId) ?: crypto.generateAesKey().also{ scope.launch{ crypto.saveChatKey(chatId,it) } }
                                            try{ toSend=crypto.aesEncrypt(txt,key); encFlag=true } catch(_:Exception){}
                                        }
                                        socket.sendMessage(chatId, text=toSend, isEncrypted=encFlag, replyTo=replyTo?.id)
                                        // fallback REST если сокет не дошел (опционально)
                                    }
                                    input=""; replyTo=null; socket.sendTyping(chatId,false); isTypingSent=false
                                }
                            }, modifier=Modifier.size(48.dp)){ Icon(Icons.Default.Send, contentDescription="Отправить") }
                        }
                    }
                    Text("Удерживайте 🎙 для голосового  •  свайп по сообщению → ответ  •  долгое нажатие → меню", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(start=16.dp,bottom=4.dp))
                }
                if (forwardMode && selectedForForward.isNotEmpty()) {
                    Surface(color=MaterialTheme.colorScheme.primaryContainer){
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment=Alignment.CenterVertically){
                            Text("Выбрано: ${selectedForForward.size}", modifier=Modifier.weight(1f))
                            OutlinedTextField(value=forwardTarget, onValueChange={ forwardTarget=it }, label={ Text("ID чата") }, singleLine=true, modifier=Modifier.width(110.dp))
                            Spacer(Modifier.width(8.dp))
                            Button(onClick={
                                scope.launch{
                                    for(id in selectedForForward) try{ api.forwardMessage(id, mapOf("targetChatId" to forwardTarget.toInt())) } catch(_:Exception){}
                                    forwardMode=false; selectedForForward=emptySet(); forwardTarget=""
                                    Toast.makeText(ctx,"Переслано в #$forwardTarget",Toast.LENGTH_SHORT).show()
                                }
                            }){ Text("Переслать") }
                        }
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.background)){
            LazyColumn(state=listState, modifier=Modifier.fillMaxSize().padding(horizontal=8.dp), contentPadding=PaddingValues(vertical=8.dp)){
                if (loadingMore) item{ Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment=Alignment.Center){ CircularProgressIndicator(modifier=Modifier.size(20.dp)) } }
                if (detail?.pinnedMessageIds?.isNotEmpty()==true) {
                    item{
                        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer), modifier=Modifier.fillMaxWidth().padding(bottom=8.dp)){
                            Column(Modifier.padding(10.dp)){
                                Text("📌 Закреплённые: ${detail!!.pinnedMessageIds.size}", style=MaterialTheme.typography.labelMedium)
                                Text("Долгое нажатие на сообщение → Закрепить", style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                items(messages, key={it.id}) { msg ->
                    val isMe = meId!=null && msg.senderId==meId
                    MessageBubble(
                        msg=msg, isMine=isMe, isPinned=msg.isPinned,
                        isPlaying=playingUrl==ApiFactory.fileUrl(msg.fileUrl),
                        forwardMode=forwardMode, selected=msg.id in selectedForForward,
                        onTogglePlay={
                            val url=ApiFactory.fileUrl(msg.fileUrl) ?: return@MessageBubble
                            if(playingUrl==url){ player.stop(); playingUrl=null } else { player.toggle(url){ playingUrl=null }; playingUrl=url }
                        },
                        onReply={ replyTo=msg },
                        onEdit={ if(isMe && !msg.deleted){ editing=msg; input=msg.text ?: "" } },
                        onDelete={ if(isMe) scope.launch{ try{ api.deleteMessage(msg.id) } catch{ socket.deleteMessage(msg.id) } } },
                        onForward={ scope.launch{ showForwardSheet=msg } },
                        onToggleForward={ selectedForForward = if(msg.id in selectedForForward) selectedForForward - msg.id else selectedForForward + msg.id },
                        onPin={ scope.launch{ try{ api.pinMessage(msg.id) } catch{ socket.pinMessage(msg.id) } } },
                        onCopy={ clipboard.setText(AnnotatedString(msg.text ?: "")); Toast.makeText(ctx,"Скопировано",Toast.LENGTH_SHORT).show() },
                        onReact={ emoji -> socket.sendReaction(msg.id, emoji) },
                        onVote={ optId -> scope.launch{ try{ val votes=api.votePoll(msg.id, mapOf("optionId" to optId)); messages=messages.map{ if(it.id==msg.id) it.copy(poll=votes) else it } } catch(_:Exception){} } },
                        onEnterForwardMode={ forwardMode=true; selectedForForward=setOf(msg.id) },
                        onReport={ reportMsg = msg }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                if(typingUser!=null) item{ Text("печатает...", style=MaterialTheme.typography.labelSmall, modifier=Modifier.padding(8.dp)) }
            }
        }
    }

    // Диалог создания опроса
    if (showPollDialog) {
        var q by remember{ mutableStateOf("") }
        var o1 by remember{ mutableStateOf("") }; var o2 by remember{ mutableStateOf("") }; var o3 by remember{ mutableStateOf("") }; var o4 by remember{ mutableStateOf("") }
        AlertDialog(
            onDismissRequest={ showPollDialog=false },
            title={ Text("Новый опрос 📊") },
            text={
                Column{
                    OutlinedTextField(value=q, onValueChange={q=it}, label={ Text("Вопрос") }, singleLine=true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value=o1, onValueChange={o1=it}, label={ Text("Вариант 1") }, singleLine=true)
                    OutlinedTextField(value=o2, onValueChange={o2=it}, label={ Text("Вариант 2") }, singleLine=true)
                    OutlinedTextField(value=o3, onValueChange={o3=it}, label={ Text("Вариант 3 (опц.)") }, singleLine=true)
                    OutlinedTextField(value=o4, onValueChange={o4=it}, label={ Text("Вариант 4 (опц.)") }, singleLine=true)
                }
            },
            confirmButton={
                TextButton(onClick={
                    val opts = listOf(o1,o2,o3,o4).filter{ it.isNotBlank() }
                    if(q.isBlank() || opts.size<2) return@TextButton
                    scope.launch{
                        try{ api.sendMessage(chatId, mapOf("type" to "poll", "text" to q.trim(), "pollOptions" to opts)) } catch(_:Exception){}
                        showPollDialog=false
                    }
                }){ Text("Создать") }
            },
            dismissButton={ TextButton(onClick={ showPollDialog=false }){ Text("Отмена") } }
        )
    }
    // Диалог пересылки
    if (showForwardSheet != null) {
        var targetId by remember{ mutableStateOf("") }
        AlertDialog(
            onDismissRequest={ showForwardSheet=null },
            title={ Text("Переслать сообщение") },
            text={ OutlinedTextField(value=targetId, onValueChange={targetId=it}, label={ Text("ID чата получателя") }, singleLine=true, placeholder={ Text("напр. 2") }) },
            confirmButton={
                TextButton(onClick={
                    val tid = targetId.toIntOrNull() ?: return@TextButton
                    scope.launch{
                        try{ api.forwardMessage(showForwardSheet!!.id, mapOf("targetChatId" to tid)); Toast.makeText(ctx,"Переслано ✓",Toast.LENGTH_SHORT).show() } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка", Toast.LENGTH_SHORT).show() }
                        showForwardSheet=null
                    }
                }){ Text("Переслать") }
            },
            dismissButton={ TextButton(onClick={ showForwardSheet=null }){ Text("Отмена") } }
        )
    }
    // Жалоба на сообщение
    if(reportMsg != null){
        ReportDialog(
            title="Жалоба на сообщение #${reportMsg!!.id}",
            onDismiss={ reportMsg=null },
            onSend={ reason, desc ->
                scope.launch{
                    try{ api.createReport(mapOf("targetType" to "message", "targetMessageId" to reportMsg!!.id, "reason" to reason, "description" to desc)); Toast.makeText(ctx,"Жалоба отправлена ✓",Toast.LENGTH_SHORT).show() } catch(e:Exception){ Toast.makeText(ctx,"Ошибка: ${e.message}",Toast.LENGTH_SHORT).show() }
                    reportMsg=null
                }
            }
        )
    }
    // Жалоба на пользователя
    if(reportUserId != null){
        ReportDialog(
            title="Жалоба на пользователя #$reportUserId",
            onDismiss={ reportUserId=null },
            onSend={ reason, desc ->
                scope.launch{
                    try{ api.createReport(mapOf("targetType" to "user", "targetUserId" to reportUserId!!, "reason" to reason, "description" to desc)); Toast.makeText(ctx,"Жалоба отправлена ✓",Toast.LENGTH_SHORT).show() } catch(e:Exception){ Toast.makeText(ctx,"Ошибка: ${e.message}",Toast.LENGTH_SHORT).show() }
                    reportUserId=null
                }
            }
        )
    }
}

@Composable
private fun ReportDialog(title:String, onDismiss:()->Unit, onSend:(String,String)->Unit){
    var reason by remember{ mutableStateOf("spam") }
    var desc by remember{ mutableStateOf("") }
    var expanded by remember{ mutableStateOf(false) }
    val reasons = listOf("spam" to "Спам", "scam" to "Мошенничество", "harassment" to "Оскорбления", "fake" to "Фейк", "nsfw" to "18+ контент", "violence" to "Насилие", "other" to "Другое")
    AlertDialog(
        onDismissRequest=onDismiss,
        title={ Text(title) },
        text={
            Column{
                ExposedDropdownMenuBox(expanded=expanded, onExpandedChange={ expanded=!expanded }){
                    OutlinedTextField(value=reasons.find{ it.first==reason }?.second ?: reason, onValueChange={}, readOnly=true, label={ Text("Причина")}, trailingIcon={ ExposedDropdownMenuDefaults.TrailingIcon(expanded=expanded) }, modifier=Modifier.menuAnchor(), singleLine=true)
                    ExposedDropdownMenu(expanded=expanded, onDismissRequest={ expanded=false }){
                        reasons.forEach{ (k,v) -> DropdownMenuItem(text={ Text(v)}, onClick={ reason=k; expanded=false }) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value=desc, onValueChange={desc=it}, label={ Text("Описание (необязательно)")}, minLines=2)
            }
        },
        confirmButton={ TextButton(onClick={ onSend(reason, desc) }){ Text("Отправить") } },
        dismissButton={ TextButton(onClick=onDismiss){ Text("Отмена") } }
    )
}

@Composable
private fun MessageBubble(
    msg: MessageDto, isMine: Boolean, isPinned: Boolean, isPlaying: Boolean,
    forwardMode: Boolean, selected: Boolean,
    onTogglePlay: ()->Unit, onReply:()->Unit, onEdit:()->Unit, onDelete:()->Unit,
    onForward:()->Unit, onToggleForward:()->Unit, onPin:()->Unit, onCopy:()->Unit, onReact:(String)->Unit,
    onVote:(Int)->Unit, onEnterForwardMode:()->Unit, onReport: ()->Unit = {}
){
    val mine=isMine
    var showMenu by remember{ mutableStateOf(false) }
    Column(modifier=Modifier.fillMaxWidth(), horizontalAlignment=if(mine) Alignment.End else Alignment.Start){
        if(msg.forwardFrom!=null) Text("↪ Переслано", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.primary)
        if(msg.isEncrypted) Text("🔒 E2E", style=MaterialTheme.typography.labelSmall, color=Color(0xFF2AABEE))
        Surface(
            shape=RoundedCornerShape(18.dp,18.dp, if(mine) 4.dp else 18.dp, if(mine) 18.dp else 4.dp),
            color=when { selected -> MaterialTheme.colorScheme.primaryContainer; mine -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.surface },
            tonalElevation=1.dp, shadowElevation=1.dp,
            modifier=Modifier.widthIn(max=300.dp).combinedClickable(
                onClick={
                    if(forwardMode) onToggleForward()
                },
                onLongClick={ showMenu=!showMenu }
            )
        ){
            Column(Modifier.padding(10.dp)){
                if(msg.deleted){
                    Text("Сообщение удалено", style=MaterialTheme.typography.bodySmall, color=if(mine) Color.White.copy(alpha=0.9f) else MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    if(msg.fileUrl!=null && msg.type=="image"){
                        AsyncImage(model=ApiFactory.fileUrl(msg.fileUrl), contentDescription=null, modifier=Modifier.widthIn(max=280.dp).clip(RoundedCornerShape(12.dp)))
                        if(!msg.text.isNullOrBlank()) Spacer(Modifier.height(6.dp))
                    }
                    if(msg.type=="voice" && msg.fileUrl!=null){
                        Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.combinedClickable(onClick=onTogglePlay, onLongClick={ showMenu=true })){
                            Icon(if(isPlaying) Icons.Default.StopCircle else Icons.Default.PlayCircle, null, tint=if(mine) Color.White else MaterialTheme.colorScheme.primary, modifier=Modifier.size(36.dp))
                            Spacer(Modifier.width(8.dp))
                            Column{ Text("Голосовое • ${msg.duration ?: 0}с", color=if(mine) Color.White else Color.Unspecified, style=MaterialTheme.typography.bodyMedium)
                                LinearProgressIndicator(progress={ if(isPlaying) 0.6f else 0f }, modifier=Modifier.width(120.dp).height(4.dp).clip(RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                    if(msg.type=="poll" && msg.poll!=null){
                        Text(msg.text ?: "Опрос", style=MaterialTheme.typography.titleSmall, color=if(mine) Color.White else Color.Unspecified)
                        Spacer(Modifier.height(8.dp))
                        msg.poll.forEach { opt ->
                            val total = msg.poll.sumOf{ it.votes }.coerceAtLeast(1)
                            val pct = opt.votes * 100 / total
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if(mine) Color.White.copy(alpha=0.15f) else MaterialTheme.colorScheme.surfaceVariant).combinedClickable(onClick={ onVote(opt.optionId) }).padding(8.dp)){
                                Text(opt.text, style=MaterialTheme.typography.bodySmall, color=if(mine) Color.White else Color.Unspecified)
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(progress={ pct/100f }, modifier=Modifier.fillMaxWidth().height(6.dp))
                                Text("$pct% • ${opt.votes} голосов", style=MaterialTheme.typography.labelSmall, color=if(mine) Color.White.copy(0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    } else if(!msg.text.isNullOrBlank()){
                        Text(msg.text!!, color=if(mine) Color.White else Color.Unspecified)
                    }
                    if(msg.fileUrl!=null && msg.type=="file") Text("📎 ${msg.fileUrl.substringAfterLast('/')}", style=MaterialTheme.typography.bodySmall, color=if(mine) Color.White else Color.Unspecified)
                    // 3.0 inline buttons ботов
                    if(msg.replyMarkup!=null){
                        Spacer(Modifier.height(8.dp))
                        msg.replyMarkup.inline_keyboard.forEach{ row ->
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                row.forEach{ btn ->
                                    OutlinedButton(onClick={
                                        // callback query
                                        kotlinx.coroutines.GlobalScope.let{ scope ->
                                            scope.launch{
                                                try{ api.callbackQuery(msg.id, mapOf("data" to (btn.callback_data ?: btn.text))) } catch(_:Exception){}
                                            }
                                        }
                                    }, modifier=Modifier.weight(1f), shape=RoundedCornerShape(8.dp), contentPadding=PaddingValues(4.dp)){
                                        Text(btn.text, style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.createdAt)), style=MaterialTheme.typography.labelSmall, color=if(mine) Color.White.copy(0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    if(msg.editedAt!=null) Text(" (изм.)", style=MaterialTheme.typography.labelSmall, color=if(mine) Color.White.copy(0.7f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    if(msg.isPinned || isPinned) { Spacer(Modifier.width(6.dp)); Icon(Icons.Default.PushPin, null, modifier=Modifier.size(12.dp), tint=if(mine) Color.White else MaterialTheme.colorScheme.primary) }
                }
            }
        }
        if(msg.reactions.isNotEmpty() && !msg.deleted){
            Row(Modifier.padding(top=4.dp)){
                msg.reactions.forEach{ r ->
                    AssistChip(onClick={ onReact(r.emoji) }, label={ Text("${r.emoji} ${r.count}") },
                        colors=AssistChipDefaults.assistChipColors(containerColor=if(r.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant),
                        modifier=Modifier.padding(end=4.dp))
                }
            }
        }
        if(showMenu && !forwardMode){
            Card(modifier=Modifier.padding(top=4.dp)){
                Column(Modifier.padding(6.dp)){
                    Row{
                        listOf("❤️","👍","😂","🔥","🎉").forEach{ e -> TextButton(onClick={ onReact(e); showMenu=false }){ Text(e) } }
                    }
                    Divider()
                    TextButton(onClick={ onReply(); showMenu=false }){ Icon(Icons.Default.Reply, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Ответить") }
                    TextButton(onClick={ onForward(); showMenu=false }){ Icon(Icons.Default.Forward, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Переслать") }
                    TextButton(onClick={ onPin(); showMenu=false }){ Icon(Icons.Default.PushPin, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(if(msg.isPinned) "Открепить" else "Закрепить") }
                    TextButton(onClick={ onCopy(); showMenu=false }){ Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Копировать") }
                    TextButton(onClick={ onReport(); showMenu=false }, colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)){ Icon(Icons.Default.Flag, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Пожаловаться") }
                    TextButton(onClick={ onEnterForwardMode(); showMenu=false }){ Icon(Icons.Default.Checklist, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Выбрать") }
                    if(isMine && !msg.deleted){
                        TextButton(onClick={ onEdit(); showMenu=false }){ Icon(Icons.Default.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Редактировать") }
                        TextButton(onClick={ onDelete(); showMenu=false }, colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)){ Icon(Icons.Default.Delete, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Удалить") }
                    }
                }
            }
        }
        if(forwardMode){
            Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.padding(top=4.dp)){
                Checkbox(checked=selected, onCheckedChange={ onToggleForward() })
                Text("Выделить", style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun EmojiBar(onPick:(String)->Unit){
    val emojis=listOf("😀","😂","❤️","🔥","👍","🎉","😍","🤔","😢","🙏","⚡","✅","🌟","🍀","🎈","🚀","💬","📌","😎","🥳","🤩","😇","🫶","👏")
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp)){
        androidx.compose.foundation.layout.FlowRow(modifier=Modifier.fillMaxWidth()){
            emojis.forEach{ e -> TextButton(onClick={ onPick(e) }){ Text(e, style=MaterialTheme.typography.titleMedium) } }
        }
    }
}
