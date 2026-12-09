package com.messenger.app.ui.chats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.ChatDto
import com.messenger.app.ui.components.VerifiedBadge
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(api: ApiService, socket: SocketManager, session: SessionManager, onOpenChat: (Int) -> Unit, onOpenFolders: ()->Unit, onOpenBots: ()->Unit, onOpenPremium: ()->Unit = {}, onOpenReports: ()->Unit = {}, onOpenVerification: ()->Unit = {}, onLogout: () -> Unit) {
    var chats by remember { mutableStateOf<List<ChatDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<com.messenger.app.data.remote.dto.UserDto>()) }
    var showNewGroup by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") } // all | direct | group | channel | unread
    val scope = rememberCoroutineScope()

    suspend fun refresh() { try{ chats = api.chats() } catch(_:Exception){} finally{ loading=false } }
    LaunchedEffect(Unit){ refresh() }
    LaunchedEffect(Unit){ socket.chatUpdated.collect{ refresh() } }
    LaunchedEffect(query){ if(query.length>=2) try{ searchResults = api.searchUsers(query) } catch(_:Exception){} else searchResults=emptyList() }

    val filtered = when(filter){
        "unread" -> chats.filter{ it.unread>0 }
        "direct" -> chats.filter{ it.type=="direct" }
        "group" -> chats.filter{ it.type=="group" }
        "channel" -> chats.filter{ it.type=="channel" }
        else -> chats
    }

    var showSfuCreate by remember{ mutableStateOf(false) }
    var sfuChatId by remember{ mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(title={ Row(verticalAlignment=Alignment.CenterVertically){ Text("Caducei"); Spacer(Modifier.width(4.dp)); VerifiedBadge(size=14.dp) } },
                actions={
                    IconButton(onClick={ onOpenPremium }){ Icon(Icons.Default.Star, contentDescription="Premium", tint=Color(0xFFFFB800)) }
                    IconButton(onClick=onOpenVerification){ Icon(Icons.Default.VerifiedUser, contentDescription="Верификация") }
                    IconButton(onClick=onOpenReports){ Icon(Icons.Default.Flag, contentDescription="Жалобы") }
                    IconButton(onClick={ showSfuCreate=true }){ Icon(Icons.Default.VideoCall, contentDescription="SFU") }
                    IconButton(onClick=onOpenFolders){ Icon(Icons.Default.Folder, contentDescription="Папки") }
                    IconButton(onClick=onOpenBots){ Icon(Icons.Default.SmartToy, contentDescription="Боты") }
                    IconButton(onClick=onLogout){ Icon(Icons.Default.Logout, contentDescription="Выйти") }
                })
        },
        floatingActionButton = { FloatingActionButton(onClick={ showNewGroup=true }){ Icon(Icons.Default.GroupAdd, contentDescription="Создать") } }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()){
            // Stories 24ч — лента сверху как в Telegram
            com.messenger.app.ui.stories.StoriesBar(api=api, onOpenUser={ uid-> /* открыть stories пользователя */ }, onAddClick={ /* picker stories */ })
            Divider()
            // фильтры как в Telegram
            ScrollableTabRow(selectedTabIndex = listOf("all","unread","direct","group","channel").indexOf(filter), edgePadding=8.dp){
                Tab(selected=filter=="all", onClick={ filter="all" }, text={ Text("Все") })
                Tab(selected=filter=="unread", onClick={ filter="unread" }, text={ Text("Непрочитанные") })
                Tab(selected=filter=="direct", onClick={ filter="direct" }, text={ Text("Личные") })
                Tab(selected=filter=="group", onClick={ filter="group" }, text={ Text("Группы") })
                Tab(selected=filter=="channel", onClick={ filter="channel" }, text={ Text("Каналы") })
            }
            OutlinedTextField(value=query, onValueChange={ query=it }, placeholder={ Text("Поиск пользователей...") }, leadingIcon={ Icon(Icons.Default.Search,null) }, modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp, vertical=8.dp), singleLine=true)
            if(searchResults.isNotEmpty()){
                Card(Modifier.fillMaxWidth().padding(horizontal=12.dp)){
                    Column{
                        searchResults.forEach{ u ->
                            ListItem(
                                headlineContent={ Row(verticalAlignment=Alignment.CenterVertically){ Text(u.displayName); if(u.isVerified){ Spacer(Modifier.width(4.dp)); VerifiedBadge(badge=u.verifiedBadge, size=14.dp) } } },
                                supportingContent={ Text("@${u.username} • ${if(u.online) "в сети" else "был(а) недавно"} • ${if(u.isVerified) "✓ верифицирован" else ""}") },
                                leadingContent={ Avatar(url=ApiFactory.fileUrl(u.avatarUrl), fallback=u.displayName.take(1).uppercase()) },
                                trailingContent={
                                    TextButton(onClick={
                                        scope.launch{
                                            try{ val r=api.createDirect(mapOf("userId" to u.id)); onOpenChat(r["id"]!!); query=""; searchResults=emptyList(); refresh() } catch(_:Exception){}
                                        }
                                    }){ Text("Чат") }
                                }
                            ); Divider()
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if(loading) Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator() }
            else if(filtered.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment=Alignment.Center){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Icon(Icons.Default.Forum, null, modifier=Modifier.size(56.dp), tint=MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp)); Text("Пока нет чатов", style=MaterialTheme.typography.titleMedium)
                    Text("Найдите пользователя выше и начните диалог, или создайте группу/канал.", style=MaterialTheme.typography.bodySmall)
                }
            } else {
                LazyColumn(modifier=Modifier.fillMaxSize()){
                    items(filtered, key={it.id}){ chat -> ChatRow(chat, onClick={ onOpenChat(chat.id) }); Divider() }
                }
            }
        }
    }
    if(showSfuCreate){
        AlertDialog(onDismissRequest={ showSfuCreate=false }, title={ Text("Групповой звонок SFU") },
            text={ Column{
                OutlinedTextField(value=sfuChatId, onValueChange={sfuChatId=it}, label={Text("ID чата (группа)")}, placeholder={Text("напр. 1")})
                Text("Создаст SFU-комнату, все участники войдут. SFU форвардит потоки.", style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={ TextButton(onClick={ val cid=sfuChatId.toIntOrNull() ?: return@TextButton; scope.launch{ try{ val r=api.createSfuRoom(mapOf("chatId" to cid, "title" to "Групповой")); showSfuCreate=false; } catch(_:Exception){} } }){ Text("Создать") } },
            dismissButton={ TextButton(onClick={ showSfuCreate=false }){ Text("Отмена") } })
    }
    if(showNewGroup){
        var type by remember{ mutableStateOf("group") }
        AlertDialog(
            onDismissRequest={ showNewGroup=false },
            title={ Text("Создать чат") },
            text={
                Column{
                    Row{ FilterChip(selected=type=="group", onClick={ type="group" }, label={ Text("Группа") }); Spacer(Modifier.width(8.dp)); FilterChip(selected=type=="channel", onClick={ type="channel" }, label={ Text("Канал") }) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value=groupTitle, onValueChange={ groupTitle=it }, label={ Text("Название") }, singleLine=true)
                    Spacer(Modifier.height(8.dp)); Text("Участников добавите после создания из чата.", style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={
                TextButton(onClick={
                    if(groupTitle.isBlank()) return@TextButton
                    scope.launch{
                        try{
                            val r = if(type=="group") api.createGroup(mapOf("title" to groupTitle.trim(), "memberIds" to emptyList<Int>()))
                                    else api.createChannel(mapOf("title" to groupTitle.trim(), "memberIds" to emptyList<Int>()))
                            showNewGroup=false; groupTitle=""; refresh(); onOpenChat(r["id"]!!)
                        } catch(_:Exception){}
                    }
                }){ Text("Создать") }
            },
            dismissButton={ TextButton(onClick={ showNewGroup=false }){ Text("Отмена") } }
        )
    }
}

@Composable
private fun ChatRow(chat: ChatDto, onClick: () -> Unit){
    val subtitle = when {
        chat.lastText != null -> chat.lastText
        chat.lastType == "poll" -> "📊 Опрос"
        chat.lastType == "image" -> "📷 Фото"
        chat.lastType == "voice" -> "🎙 Голосовое"
        chat.lastType == "file" -> "📎 Файл"
        else -> if(chat.type=="group") "Группа" else if(chat.type=="channel") "Канал" else "Начните общение"
    }
    ListItem(
        headlineContent={ Row(verticalAlignment=Alignment.CenterVertically){
            Text(chat.title ?: "Чат #${chat.id}", maxLines=1, overflow=TextOverflow.Ellipsis, modifier=Modifier.weight(1f, false))
            if(chat.otherUser?.isVerified==true){ Spacer(Modifier.width(4.dp)); VerifiedBadge(badge=chat.otherUser.verifiedBadge, size=14.dp) }
            if(chat.isEncrypted){ Spacer(Modifier.width(4.dp)); Icon(Icons.Default.Lock, contentDescription="E2E", modifier=Modifier.size(14.dp), tint=Color(0xFF2AABEE)) }
            if(chat.pinnedCount>0){ Spacer(Modifier.width(4.dp)); Icon(Icons.Default.PushPin, contentDescription="Закреп", modifier=Modifier.size(14.dp), tint=MaterialTheme.colorScheme.primary) }
        }},
        supportingContent={ Text(subtitle ?: "", maxLines=1, overflow=TextOverflow.Ellipsis, color=MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingContent={ Avatar(url=ApiFactory.fileUrl(chat.avatarUrl), fallback=(chat.title?.take(1) ?: "#").uppercase()) },
        trailingContent={
            Column(horizontalAlignment=Alignment.End){
                if(chat.lastAt!=null) Text(formatTime(chat.lastAt), style=MaterialTheme.typography.labelSmall)
                if(chat.unread>0){ Spacer(Modifier.height(4.dp)); Badge(containerColor=MaterialTheme.colorScheme.primary){ Text(chat.unread.toString(), color=MaterialTheme.colorScheme.onPrimary) } }
            }
        },
        modifier=Modifier.clickable(onClick=onClick)
    )
}

@Composable
fun Avatar(url: String?, fallback: String, isGroup:Boolean=false, size:Int=48){
    if(url!=null) AsyncImage(model=url, contentDescription=null, modifier=Modifier.size(size.dp).clip(CircleShape))
    else Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primaryContainer, modifier=Modifier.size(size.dp)){
        Box(contentAlignment=Alignment.Center){ Text(fallback, style=MaterialTheme.typography.titleMedium, color=MaterialTheme.colorScheme.onPrimaryContainer) }
    }
}
private fun formatTime(ms:Long): String{
    val cal=Calendar.getInstance().apply{ timeInMillis=ms }; val now=Calendar.getInstance()
    return if(cal.get(Calendar.DAY_OF_YEAR)==now.get(Calendar.DAY_OF_YEAR) && cal.get(Calendar.YEAR)==now.get(Calendar.YEAR)) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
    else SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(ms))
}
