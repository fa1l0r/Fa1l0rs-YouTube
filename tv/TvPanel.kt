package com.fa1l0r.youtube

import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.*
import android.text.InputType
import android.view.*
import android.widget.*
import com.v2ray.ang.core.CoreNativeManager
import org.json.*
import java.util.concurrent.*

class TvPanel:Activity(){
    companion object {
        const val BRAND="Fa1l0r’s YouTube"
        internal val serial=Executors.newSingleThreadExecutor()
        private val probes=Executors.newFixedThreadPool(2)
        @JvmStatic fun badge(view:View){
            val root=view.rootView.findViewById<FrameLayout>(android.R.id.content) ?: return
            if(root.findViewWithTag<View>("vpn.status")!=null)return
            val v=TextView(root.context).apply{
                tag="vpn.status"
                setTextColor(Color.rgb(240,240,240));textSize=13f
                setPadding(16,6,16,6);setBackgroundColor(0xe51a1a1a.toInt())
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            root.addView(v,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            v.post(object:Runnable{
                override fun run(){
                    if(!v.isAttachedToWindow)return
                    v.text=BRAND+"    •    VPN "+Tunnel.status()
                    v.postDelayed(this,2000)
                }
            })
        }
    }
    private lateinit var list:ListView
    private lateinit var status:TextView
    private lateinit var info:TextView
    private val rows=mutableListOf<Pair<String,()->Unit>>()
    private var data=JSONObject()
    private var stopRow=-1
    private var consentEpoch=-1L
    private fun disconnect(){
        Tunnel.stop(this)
        status.text="●   VPN   "+Tunnel.status()
        status.setTextColor(Color.LTGRAY)
        info.text="Автозапуск приостановлен до ручного подключения"
    }
    private var busy=false
    private val prefs by lazy {getSharedPreferences("auto",0)}
    private val mint=Color.rgb(255,255,255)
    private val dark=Color.rgb(15,15,15)
    private fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
    private fun label(size:Float,color:Int)=TextView(this).apply{
        textSize=size;setTextColor(color);setPadding(dp(16),dp(6),dp(16),dp(6))
    }
    private var page=-1
    private var pending:android.net.Uri?=null
    private val navigation=ArrayList<TextView>()
    private lateinit var heading:TextView
    private val titles=listOf("Серверы","Подключение","Подписки","Автозапуск")
    private var shown=emptyList<JSONObject>()
    private fun options(index:Int){
        if(busy || page!=0)return
        val node=shown.getOrNull(index) ?: return
        val id=node.getString("id")
        val star=data.optJSONArray("stars") ?: JSONArray()
        val pinned=(0 until star.length()).any{star.getString(it)==id}
        val choices=arrayOf("Подключить",if(pinned)"Убрать из избранного" else "В избранное","Отключить VPN","Закрыть")
        AlertDialog.Builder(this).setTitle(node.getString("name")).setItems(choices){_,i->
            when(i){
                0->rows[index].second()
                1->task("Сохраняем…"){
                    val next=Vault.load(this)
                    val stars=next.optJSONArray("stars") ?: JSONArray()
                    val at=(0 until stars.length()).firstOrNull{stars.getString(it)==id}
                    if(at!=null)stars.remove(at) else stars.put(id)
                    next.put("stars",stars)
                    Vault.save(this,next);next
                }
                2->disconnect()
            }
        }.show()
    }
    private fun pill(fill:Int,r:Int)=GradientDrawable().apply {
        cornerRadius=dp(r).toFloat();setColor(fill)
    }
    private fun paintNav(){
        navigation.forEachIndexed { i,v->
            v.background=pill(when{v.hasFocus()->Color.WHITE;page==i->0xff303030.toInt();else->Color.TRANSPARENT},25)
            v.setTextColor(if(v.hasFocus())dark else Color.WHITE)
        }
    }
    private fun choose(i:Int){
        if(busy || !data.has("feeds")){info.text="Дождитесь завершения операции";return}
        page=i
        render()
        list.setSelection(0)
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor=dark
        window.navigationBarColor=dark
        val box=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            setBackgroundColor(dark);setPadding(dp(36),dp(26),dp(40),dp(24))
        }
        val rail=LinearLayout(this).apply {orientation=LinearLayout.VERTICAL}
        box.addView(rail,LinearLayout.LayoutParams(dp(223),-1))
        rail.addView(label(18f,Color.WHITE).apply{
            text=BRAND;setTypeface(null,Typeface.BOLD);gravity=Gravity.CENTER_VERTICAL
        },LinearLayout.LayoutParams(-1,dp(58)))
        rail.addView(label(13f,0xffff4057.toInt()).apply{text="VPN";letterSpacing=0.12f;setTypeface(null,Typeface.BOLD)})
        titles.forEachIndexed{i,title->
            val entry=label(17f,Color.WHITE).apply{
                text=title;isFocusable=true;isClickable=true;gravity=Gravity.CENTER_VERTICAL
                setOnFocusChangeListener{_,_->paintNav()}
                setOnClickListener{choose(i)}
                setOnKeyListener{_,code,e->
                    if(code!=KeyEvent.KEYCODE_DPAD_RIGHT)false else {
                        if(e.action==KeyEvent.ACTION_DOWN)choose(i)
                        true
                    }
                }
            }
            navigation.add(entry)
            rail.addView(entry,LinearLayout.LayoutParams(-1,dp(48)).apply{bottomMargin=dp(4)})
        }
        rail.addView(label(16f,Color.WHITE).apply{
            text="Отключить VPN";isFocusable=true;isClickable=true;gravity=Gravity.CENTER_VERTICAL
            background=pill(0xff302020.toInt(),24)
            setOnFocusChangeListener{_,focused->
                background=pill(if(focused)Color.WHITE else 0xff302020.toInt(),24)
                setTextColor(if(focused)dark else Color.WHITE)
            }
            setOnClickListener{disconnect()}
        },LinearLayout.LayoutParams(-1,dp(46)))
        val pane=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            setPadding(dp(32),0,0,0)
        }
        box.addView(pane,LinearLayout.LayoutParams(0,-1,1f))
        heading=label(26f,Color.WHITE).apply{setTypeface(null,Typeface.BOLD);text="VPN"}
        pane.addView(heading)
        status=label(16f,Color.WHITE);pane.addView(status)
        info=label(15f,Color.LTGRAY).apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END}
        pane.addView(info)
        list=ListView(this).apply {
            divider=android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            dividerHeight=dp(6)
            setSelector(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setOnKeyListener{_,code,e->
                if(code==KeyEvent.KEYCODE_DPAD_RIGHT && page==0 && shown.isNotEmpty()){
                    if(e.action==KeyEvent.ACTION_DOWN && e.repeatCount==0)options(selectedItemPosition)
                    true
                }else if(code==KeyEvent.KEYCODE_DPAD_LEFT && page in navigation.indices){
                    if(e.action==KeyEvent.ACTION_DOWN)navigation[page].requestFocus()
                    true
                }else false
            }
            setOnItemClickListener { _,_,pos,_->if(pos==stopRow)disconnect() else if(!busy)rows.getOrNull(pos)?.second?.invoke() else info.text="Дождитесь завершения операции" }
            adapter=object:BaseAdapter(){
                override fun getCount()=rows.size
                override fun getItem(i:Int)=rows[i].first
                override fun getItemId(i:Int)=i.toLong()
                override fun getView(i:Int,old:View?,parent:ViewGroup):View{
                    val v=old as? TextView ?: label(17f,Color.WHITE).apply{
                        gravity=Gravity.CENTER_VERTICAL;minHeight=dp(46);setSingleLine()
                        val states=arrayOf(intArrayOf(android.R.attr.state_selected),intArrayOf(android.R.attr.state_pressed),intArrayOf())
                        setTextColor(android.content.res.ColorStateList(states,intArrayOf(dark,dark,Color.WHITE)))
                        background=android.graphics.drawable.StateListDrawable().apply{
                            states.forEachIndexed { index,set->addState(set,GradientDrawable().apply{
                                cornerRadius=dp(14).toFloat();setColor(if(index<2)mint else Color.rgb(35,35,35))
                            }) }
                        }
                    }
                    v.text=getItem(i)
                    return v
                }
            }
        }
        pane.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(box)
        status.post(object:Runnable{
            override fun run(){
                if(isDestroyed)return
                val vpn=Tunnel.status()
                val ping=Tunnel.ms()
                status.text="●   VPN   "+vpn+(if(ping<0)"" else "   "+TvExtras.latency(ping)+" "+ping+" мс")+
                    (if(Tunnel.server().isEmpty())"" else "\n"+Tunnel.server())
                status.setTextColor(if(vpn.startsWith("Подключён"))0xff8adfa6.toInt() else Color.LTGRAY)
                status.postDelayed(this,500)
            }
        })
        task("Загрузка…"){Vault.load(this)}
    }
    private fun task(note:String,after:()->Unit={},work:()->JSONObject){
        if(busy)return
        val ticket=Tunnel.epoch
        busy=true
        info.text=note
        serial.execute {
            val result=runCatching { work() }
            runOnUiThread {
                if(!isDestroyed){
                    busy=false
                    result.onSuccess {data=it;render();if(ticket==Tunnel.epoch)after()}.onFailure{
                        info.text=if(it is NoServer)"Нет доступных серверов" else (it as? SubscriptionText.Invalid)?.message ?: "Не удалось загрузить данные. Проверьте доступ к файлу, сеть и адрес подписки."
                        if(rows.isEmpty())rows.add("Повторить"){task("Загрузка…"){Vault.load(this)}}
                        (list.adapter as BaseAdapter).notifyDataSetChanged()
                    }
                    pending?.let {pending=null;importDocument(it)}
                }
            }
        }
    }
    private fun MutableList<Pair<String,()->Unit>>.add(s:String,action:()->Unit){add(s to action)}
    private fun render(){
        val pos=list.selectedItemPosition.coerceAtLeast(0)
        rows.clear();stopRow=-1
        val nodes=data.nodes()
        if(page<0)page=if(nodes.isEmpty())2 else 0
        heading.text=titles[page]
        paintNav()
        info.text=when(page){
            2->"Выберите TXT с одной HTTPS-ссылкой или введите адрес вручную."
            3->"Сначала подключитесь вручную и разрешите VPN в Android."
            else->"Выбран сервер  •  "+(data.chosen()?.optString("name") ?: "нет")+"     Всего  "+nodes.size
        }
        if(page<=1 && nodes.isEmpty())rows.add("Добавить подписку"){choose(2)}
        if(page==1 && nodes.isNotEmpty()){
            rows.add("▶    Подключить выбранный сервер"){connect()}
            stopRow=rows.size
            rows.add("■    Отключить VPN"){disconnect()}
            rows.add("◎    Проверить задержку и подключить самый быстрый"){test(true)}
            rows.add("Внешний IP и страна через VPN"){
                AlertDialog.Builder(this).setTitle("Проверить адрес выхода?")
                    .setMessage("Запрос через VPN передаст сервису api.country.is адрес выхода. Адрес не сохраняется.")
                    .setPositiveButton("Проверить"){_,_->
                        var reply=""
                        task("Получаем адрес…",{info.text=reply}){
                            reply=runCatching{TvExtras.country(this)}.getOrDefault("Проверьте подключение VPN или доступность country.is")
                            Vault.load(this)
                        }
                    }.setNegativeButton("Отмена",null).show()
            }
            val fallback=data.optBoolean("failover",true)
            rows.add("Перейти на резервный сервер при обрыве   ·   "+if(fallback)"Вкл" else "Выкл"){
                task("Сохраняем…",{if(Tunnel.status()!="Отключён")Tunnel.command(this,"OPTIONS")}){
                    val db=Vault.load(this).put("failover",!fallback)
                    Vault.save(this,db);db
                }
            }
            rows.add("Проверить доступ к YouTube"){if(Tunnel.status()=="Отключён")info.text="Сначала запустите VPN" else Tunnel.command(this,"TEST")}
            val node=data.chosen()
            val raw=node?.optJSONObject("config")
            if(node!=null && raw!=null && !raw.has("dns") && !raw.has("routing")){
                val secure=node.optBoolean("secureDns",true)
                rows.add("DNS сервера   ·   "+(if(secure)"HTTPS" else "Обычный")+"   ·   Сменить и подключить"){
                    task("Смена DNS…",::connect){
                        val next=Vault.load(this)
                        next.chosen()?.put("secureDns",!secure)
                        Vault.save(this,next);next
                    }
                }
            }
            rows.add("↕    Проверить задержку всех серверов"){test(false)}
        }
        if(page==2){
            rows.add("Добавить из TXT-файла"){pick()}
            rows.add("Ввести ссылку вручную"){prompt()}
            if(nodes.isNotEmpty())rows.add("Обновить все подписки"){update(null)}
            val daily=prefs.getBoolean("daily",false)
            rows.add("Обновлять раз в сутки   ·   "+if(daily)"Вкл" else "Выкл"){
                runCatching{TvExtras.schedule(this,!daily)}.onSuccess{
                    prefs.edit().putBoolean("daily",!daily).apply();render()
                }.onFailure{info.text="Не удалось настроить фоновое обновление"}
            }
            val sync=prefs.getLong("synced",0)
            if(sync>0)info.text="Фоновое обновление   ·   "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(sync))
        }
        if(page==3)for((key,name) in listOf("launch" to "При запуске приложения","boot" to "При включении ТВ")){
            val enabled=prefs.getBoolean(key,false) && !Tunnel.locked(this)
            rows.add(name+"     ·     "+if(enabled)"Вкл" else "Выкл"){
                if(!enabled)Tunnel.unlock(this)
                prefs.edit().putBoolean(key,!enabled).apply();render()
            }
        }
        if(page==2)data.getJSONArray("feeds").items().forEachIndexed { i,f->
            rows.add("Подписка "+(i+1)+"    ·    "+java.net.URL(f.getString("url")).host+"    ·    Управление"){
                AlertDialog.Builder(this).setItems(arrayOf("Обновить","Удалить","Отмена")){_,n->
                    if(n==0)update(f.getString("url"))
                    if(n==1)task("Удаление…", {if(data.chosen()==null)disconnect()}){
                        val next=Vault.load(this)
                        next.getJSONArray("feeds").remove(i)
                        Vault.save(this,next);next
                    }
                }.show()
            }
        }
        val stars=data.optJSONArray("stars") ?: JSONArray()
        val fav=(0 until stars.length()).map{stars.getString(it)}.toSet()
        shown=if(page!=0)emptyList() else nodes.sortedWith(compareBy<JSONObject>(
            {it.getString("id")!=data.optString("selected")},
            {it.getString("id") !in fav},
            {it.optLong("ms",-1).takeIf{d->d>=0} ?: Long.MAX_VALUE}))
        if(shown.isNotEmpty())info.text="OK  Подключить     →  Избранное и действия     ←  Меню"
        shown.forEachIndexed{i,node->
            val chosen=data.optString("selected")==node.getString("id")
            val ms=node.optLong("ms",-2)
            val delay=when{ms>=0->"   "+TvExtras.latency(ms)+" "+ms+" мс";ms== -1L->"   🔴 нет связи";else->""}
            val mark=if(node.getString("id") in fav)"★   " else ""
            rows.add((if(chosen)"▶   " else "     ")+mark+TvExtras.region(node.getString("name"))+node.getString("name").take(34)+delay){
                task("Выбор…",{list.setSelection(0);connect()}){
                    val next=Vault.load(this).put("selected",node.getString("id"))
                    Vault.save(this,next);next
                }
            }
        }
        (list.adapter as BaseAdapter).notifyDataSetChanged()
        list.setSelection(pos.coerceAtMost(rows.lastIndex));list.requestFocus()
    }
    private fun pick(){
        for(action in listOf(Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT)){
            val request=Intent(action).apply{
                addCategory(Intent.CATEGORY_OPENABLE)
                type="*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {startActivityForResult(request,41);return}
            catch(_:ActivityNotFoundException){}
            catch(_:SecurityException){}
        }
        info.text="Нет приложения для выбора файлов. Установите файловый менеджер для ТВ или введите ссылку вручную."
    }
    private fun importDocument(uri:android.net.Uri){
        if(uri.scheme!="content"){info.text="Файл недоступен. Выберите TXT через системный диалог.";return}
        if(busy){pending=uri;return}
        update(null,uri)
    }
    private fun prompt(){
        val edit=EditText(this).apply {
            hint="https://…";setSingleLine()
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val dlg=AlertDialog.Builder(this).setTitle("Адрес подписки").setView(edit)
            .setPositiveButton("Добавить"){_,_->update(edit.text.toString().trim())}
            .setNegativeButton("Отмена",null).create()
        dlg.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        dlg.show();edit.requestFocus()
    }
    private fun update(typed:String?,doc:android.net.Uri?=null)=task("Загружаем подписку…",{
        choose(0)
        info.text="Подписки обновлены   •   Серверов  "+data.nodes().size
    }){
        val url=if(doc==null)typed?.let{SubscriptionText.validate(it)} else {
            val stream=contentResolver.openInputStream(doc) ?: error("file")
            stream.use {SubscriptionText.read(it)}
        }
        val next=Vault.load(this)
        val feeds=next.getJSONArray("feeds")
        val urls=if(url!=null)listOf(url) else feeds.items().map{it.getString("url")}
        for(u in urls){
            val i=feeds.items().indexOfFirst{it.getString("url")==u}
            val item=if(i<0)Imports.fetch(u) else TvExtras.refresh(feeds.getJSONObject(i))
            if(i<0)feeds.put(item) else feeds.put(i,item)
        }
        if(next.chosen()==null)next.put("selected",next.nodes().first().getString("id"))
        Vault.save(this,next);next
    }
    private fun test(auto:Boolean,ticket:Long=Tunnel.epoch)=task("Проверка…",{if(auto)connect()}){
        val next=Vault.load(this)
        CoreNativeManager.initCoreEnv(this)
        val nodes=next.nodes()
        val jobs=nodes.map{ node->probes.submit<Long>{
            if(ticket!=Tunnel.epoch)-1L else CoreNativeManager.measureOutboundDelay(Imports.config(this,node,true),PROBE)
        }}
        jobs.forEachIndexed{i,job->
            nodes[i].put("ms",job.get())
            runOnUiThread{if(ticket==Tunnel.epoch)info.text="Проверено "+(i+1)+" из "+nodes.size}
        }
        if(ticket!=Tunnel.epoch)return@task Vault.load(this)
        val best=nodes.filter{it.getLong("ms")>=0}.minByOrNull{it.getLong("ms")}
        if(auto && best!=null)next.put("selected",best.getString("id"))
        Vault.save(this,next)
        if(auto && best==null)throw NoServer()
        next
    }
    private class NoServer:Exception()
    private fun connect(){
        if(data.chosen()==null){choose(0);info.text="Выберите сервер и нажмите OK";return}
        consentEpoch=Tunnel.epoch
        info.text="Выбран  ·  "+(data.chosen()?.optString("name") ?: "")
        val request=VpnService.prepare(this)
        if(request==null)Tunnel.command(this,"CONNECT") else startActivityForResult(request,9)
    }
    override fun onActivityResult(code:Int,result:Int,intent:Intent?){
        super.onActivityResult(code,result,intent)
        if(code==41 && result==RESULT_OK){
            val uri=intent?.data
            if(uri!=null)importDocument(uri) else info.text="Не удалось открыть выбранный файл."
        }
        if(code==9 && result!=RESULT_OK)info.text="Android не разрешил VPN"
        if(code==9 && result==RESULT_OK && consentEpoch==Tunnel.epoch)Tunnel.command(this,"CONNECT")
    }
}
