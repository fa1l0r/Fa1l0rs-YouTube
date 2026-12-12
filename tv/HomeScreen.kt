package com.fa1l0r.youtube

import com.liskovsoft.mediaserviceinterfaces.oauth.Account
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager
import com.liskovsoft.sharedutils.okhttp.TvAdFilter
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SponsorBlockSettingsPresenter
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.VpnService
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.widget.*
import com.bumptech.glide.Glide
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup as M
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter
import com.liskovsoft.smartyoutubetv2.common.app.presenters.SearchPresenter
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter
import org.json.JSONObject

class HomeScreen(private val host:Activity):LinearLayout(host){
    private val scale=minOf(resources.displayMetrics.widthPixels/1280f,resources.displayMetrics.heightPixels/720f)
    private fun u(i:Int)=if(i<=0)i else (i*scale+0.5f).toInt().coerceAtLeast(1)
    private val white=Color.WHITE
    private val dim=0xffb3b3b3.toInt()
    private val black=0xff101010.toInt()
    private val red=0xffff193e.toInt()
    private val green=0xff40db98.toInt()
    private val grey=0xff262626.toInt()
    private val line=0xff393939.toInt()
    private val browse get()=BrowsePresenter.instance(host)
    private val rail=ScrollView(host)
    private val prefs=host.getSharedPreferences("auto",0)
    private var columns=prefs.getInt("columns",4).coerceIn(3,5)
    private val mini=LinearLayout(host)
    private val portrait=ImageView(host)
    private var remembered=-1
    private var savedSection=-1
    private var savedVideo:String?=null
    private var savedY=0
    private fun restorePosition(){
        if(savedSection!=current || remembered<0 || clips.isEmpty())return
        val index=if(savedVideo!=null)clips.indexOfFirst{it.videoId==savedVideo} else remembered
        if(index !in clips.indices)return
        remembered=-1
        feed.post{
            if(visibility==VISIBLE && index in clips.indices){
                feed.requestFocus();feed.setSelection(index)
                feed.setSelectionFromTop(index,savedY)
            }
        }
    }
    private fun collapse(value:Boolean){
        rail.visibility=if(value)GONE else VISIBLE
        mini.visibility=if(value)VISIBLE else GONE
        prefs.edit().putBoolean("mini",value).apply()
        feed.post{cards.notifyDataSetChanged()}
    }
    private fun adSettings(){
        val (d,body)=profileBox("Реклама и SponsorBlock",650)
        val data=SponsorBlockData.instance(host)
        fun flag(value:Boolean)=if(value)"Вкл" else "Выкл"
        val redraw=mutableListOf<()->Unit>()
        val scroll=ScrollView(host)
        val rows=stack(true)
        scroll.addView(rows)
        body.put(scroll,-1,408,gap=8)
        fun setting(label:()->String,change:()->Unit):TextView{
            val v=button(label(),{change();redraw.forEach{it()}},16,"",true)
            redraw.add{v.text=label()}
            rows.put(v,-1,46,gap=5)
            return v
        }
        val filter=setting({"AdBlock   ·   Рекламные запросы   ·   "+flag(TvAdFilter.isEnabled())}){
            val on=!TvAdFilter.isEnabled()
            prefs.edit().putBoolean("adFilter",on).apply()
            TvAdFilter.setEnabled(on)
        }
        setting({"SponsorBlock   ·   "+flag(data.isSponsorBlockEnabled)}){
            data.setSponsorBlockEnabled(!data.isSponsorBlockEnabled)
        }
        val cats=listOf(
            SponsorSegment.CATEGORY_SPONSOR to "Спонсорские вставки",
            SponsorSegment.CATEGORY_SELF_PROMO to "Самореклама автора",
            SponsorSegment.CATEGORY_INTRO to "Заставки",
            SponsorSegment.CATEGORY_OUTRO to "Концовки",
            SponsorSegment.CATEGORY_INTERACTION to "Просьбы лайкнуть и подписаться",
            SponsorSegment.CATEGORY_PREVIEW_RECAP to "Анонсы и повторы",
            SponsorSegment.CATEGORY_MUSIC_OFF_TOPIC to "Разговоры в клипах")
        val modes=listOf(SponsorBlockData.ACTION_SKIP_WITH_TOAST to "Пропуск с уведомлением",
            SponsorBlockData.ACTION_SKIP_ONLY to "Тихий пропуск",
            SponsorBlockData.ACTION_SHOW_DIALOG to "Спросить",
            SponsorBlockData.ACTION_DO_NOTHING to "Не пропускать")
        for((cat,name) in cats){
            setting({name+"   ·   "+(modes.firstOrNull{it.first==data.getAction(cat)}?.second ?: "По умолчанию")}){
                val i=modes.indexOfFirst{it.first==data.getAction(cat)}
                data.setAction(cat,modes[(i+1)%modes.size].first)
            }
        }
        setting({"Минимальная длина вставки   ·   "+if(data.ignoredDurationMs==0L)"Любая" else (data.ignoredDurationMs/1000).toString()+" с"}){
            val limits=listOf(0L,3000L,5000L,10000L,15000L)
            data.setIgnoredDurationMs(limits[(limits.indexOf(data.ignoredDurationMs)+1)%limits.size])
        }
        setting({"Пропускать только рекламу и саморекламу"}){
            data.setSponsorBlockEnabled(true)
            for(cat in data.allCategories){
                val ad=cat==SponsorSegment.CATEGORY_SPONSOR || cat==SponsorSegment.CATEGORY_SELF_PROMO
                data.setAction(cat,if(ad)SponsorBlockData.ACTION_SKIP_WITH_TOAST else SponsorBlockData.ACTION_DO_NOTHING)
            }
            data.setIgnoredDurationMs(0L)
            Toast.makeText(host,"SponsorBlock включён. Заставки и концовки остаются.",Toast.LENGTH_SHORT).show()
        }
        setting({"Все настройки SponsorBlock"}){
            d.dismiss()
            SponsorBlockSettingsPresenter.instance(host).show()
        }
        body.put(title("OK меняет режим. Настройки пропуска применяются со следующего видео.",14,dim),-1,30,gap=12)
        body.put(title("SponsorBlock работает по меткам зрителей, кроме прямых эфиров.",14,dim),-1,26)
        d.show()
        filter.requestFocus()
    }
    // Never pass SmartTube account data, URLs, credentials or subscription details.
    private val youtubeTv="com.google.android.youtube.tv"
    private val musicTv="com.google.android.youtube.tvmusic"
    private fun officialIntent(id:String):Intent?{
        val pm=host.packageManager
        return runCatching{
            (pm.getLeanbackLaunchIntentForPackage(id) ?: pm.getLaunchIntentForPackage(id))
                ?.takeIf{it.component?.packageName==id}
        }.getOrNull()
    }
    private fun openStore(id:String){
        val market=Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://details?id="+id))
            .setPackage("com.android.vending")
        runCatching{host.startActivity(market)}.onFailure{
            Toast.makeText(host,"Google Play недоступен. Проверьте приложения в настройках ТВ.",Toast.LENGTH_LONG).show()
        }
    }
    private fun official(music:Boolean){
        val tv=officialIntent(youtubeTv)
        val id=if(music && tv!=null)musicTv else youtubeTv
        val open=if(id==musicTv)officialIntent(musicTv) else if(!music)tv else null
        if(open!=null && runCatching{host.startActivity(open)}.isSuccess)return
        val name=if(id==musicTv)"YouTube Music" else "YouTube для Android TV"
        val (d,body)=profileBox(name,590)
        val line=if(music && tv==null)"Для музыки нужен официальный YouTube на ТВ."
            else "Приложение недоступно. Установите или включите его."
        body.put(title(line,16,dim),-1,36)
        if(id==musicTv)body.put(title("Также можно открыть раздел «Музыка» в YouTube.",15,dim),-1,34)
        val store=button("Открыть в Google Play",{d.dismiss();openStore(id)},16)
        body.put(store,-1,46,gap=10)
        if(id==musicTv)body.put(button("Открыть YouTube",{d.dismiss();official(false)},16),-1,46,gap=8)
        body.put(button("Назад",{d.dismiss()},15),-1,44,gap=8)
        d.show()
        store.requestFocus()
    }
    private fun guestSettings(){
        val (d,body)=profileBox("Гость без блокировщиков",620)
        for(s in listOf("Отключить текущий профиль, AdBlock и SponsorBlock",
            "в Fa1l0r’s YouTube? Профили останутся в списке.",
            "Для Premium выберите свой аккаунт в приложении Google.",
            "Системный VPN продолжит работать и для него.")){
            body.put(title(s,16,dim),-1,31)
        }
        val applyGuest=button("Перейти в гостевой режим",{
            d.dismiss()
            pendingSection=null
            prefs.edit().putBoolean("adFilter",false).apply()
            TvAdFilter.setEnabled(false)
            SponsorBlockData.instance(host).setSponsorBlockEnabled(false)
            selectProfile(null)
            Toast.makeText(host,"Гостевой режим. AdBlock и SponsorBlock выключены.",Toast.LENGTH_LONG).show()
        },16)
        body.put(applyGuest,-1,48,gap=14)
        body.put(button("Отмена",{d.dismiss()},15),-1,44,gap=6)
        d.show()
        applyGuest.requestFocus()
    }
    private fun options(){
        val indicator=prefs.getBoolean("playerVpn",true)
        val menu=arrayOf("Размер карточек   ·   "+columns+" в ряд",
            "VPN в плеере   ·   "+if(indicator)"Вкл" else "Выкл",
            "Обновления приложения","Очистить кэш обложек","Настройки SmartTube","Реклама и SponsorBlock",
            "Гость без блокировщиков")
        android.app.AlertDialog.Builder(host).setTitle("Настройки").setItems(menu){_,i->
            when(i){
                0->android.app.AlertDialog.Builder(host).setTitle("Размер карточек").setSingleChoiceItems(
                    arrayOf("Крупные   ·   3 в ряд","Обычные   ·   4 в ряд","Компактные   ·   5 в ряд"),columns-3){dialog,n->
                    columns=n+3;prefs.edit().putInt("columns",columns).apply()
                    feed.numColumns=columns;feed.post{cards.notifyDataSetChanged()};dialog.dismiss()
                }.show()
                1->prefs.edit().putBoolean("playerVpn",!indicator).apply()
                2->host.startActivity(Intent(host,Updates::class.java))
                3->{
                    Glide.get(host).clearMemory()
                    TvPanel.serial.execute{
                        Glide.get(host.applicationContext).clearDiskCache()
                        host.runOnUiThread{if(!host.isDestroyed)Toast.makeText(host,"Кэш обложек очищен",Toast.LENGTH_SHORT).show()}
                    }
                }
                4->{display(false);browse.selectSection(M.TYPE_SETTINGS)}
                5->adSettings()
                6->guestSettings()
            }
        }.show()
    }
    private val auth get()=browse.tvSignIn()
    private val accountTitle by lazy { title("Войти",14,white,true) }
    private lateinit var accountEntry:TextView
    private var profileDialog:android.app.Dialog?=null
    private var activeProfile:Account?=null
    private var profileReady=false
    private var pendingSection:Int?=null
    private val accountListener=MediaServiceManager.AccountChangeListener{
        post{if(isAttachedToWindow && !host.isDestroyed)updateProfile(true)}
    }
    private fun selectedAccount()=auth.selectedAccount
    private fun accountList()=auth.accounts.orEmpty().filterNotNull().toList()
    private fun accountName(a:Account?)=a?.name?.takeIf{it.isNotBlank()} ?: if(a==null)"Войти" else "Канал YouTube"
    private fun picture(view:ImageView,a:Account?){
        val url=a?.avatarImageUrl?.let{if(it.startsWith("//"))"https:"+it else it}
        Glide.with(host).load(url).circleCrop().placeholder(icon("account")).error(icon("account")).into(view)
    }
    private fun avatar(){
        val a=selectedAccount()
        accountTitle.text=accountName(a)
        accountEntry.text=if(a==null)"Войти в YouTube" else "Аккаунты"
        portrait.contentDescription=accountTitle.text
        picture(portrait,a)
    }
    private fun updateProfile(force:Boolean=false){
        val id=selectedAccount()
        val changed=profileReady && activeProfile!==id
        profileReady=true
        activeProfile=id
        avatar()
        if(!changed && !force)return
        remembered=-1;savedSection=-1;savedVideo=null;savedY=0
        muted=false
        reset()
        feed.setSelection(0)
        val target=if(id==null)M.TYPE_HOME else pendingSection ?: M.TYPE_HOME
        if(profileDialog==null)pendingSection=null
        if(browse.currentSection?.id==target)browse.refresh(false) else browse.selectSection(target)
    }
    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        MediaServiceManager.instance().addAccountListener(accountListener)
    }
    override fun onDetachedFromWindow(){
        MediaServiceManager.instance().removeAccountListener(accountListener)
        profileDialog?.dismiss()
        super.onDetachedFromWindow()
    }
    private fun profileBox(label:String,width:Int):Pair<android.app.Dialog,LinearLayout>{
        profileDialog?.dismiss()
        val d=android.app.Dialog(host)
        profileDialog=d
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val content=stack(true)
        content.setPadding(u(24),u(20),u(24),u(22))
        content.background=box(0xff191919.toInt(),20,line)
        content.put(title(label,22,white,true),-1,38)
        d.setContentView(content)
        d.window?.apply{
            setBackgroundDrawableResource(android.R.color.transparent)
            addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            setLayout(u(width),WindowManager.LayoutParams.WRAP_CONTENT)
        }
        d.setOnDismissListener{if(profileDialog===d)profileDialog=null}
        return d to content
    }
    private fun selectProfile(a:Account?){
        val same=selectedAccount()===a
        AccountSelectionPresenter.instance(host).selectAccount(a)
        if(same)updateProfile(true)
    }
    private fun accounts(section:Int?=null){
        pendingSection=section
        val all=accountList()
        val (d,body)=profileBox("Профили SmartTube",512)
        d.setOnCancelListener{pendingSection=null}
        val rows=stack(true)
        val scroll=ScrollView(host)
        scroll.addView(rows)
        body.put(scroll,-1,if(all.size>5)320 else -2,gap=8)
        var focus:View?=null
        for((i,a) in all.withIndex()){
            val row=stack()
            val photo=ImageView(host)
            picture(photo,a)
            val active=a.isSelected
            val label=a.name?.takeIf{it.isNotBlank()} ?: "Канал "+(i+1)
            val name=title(label,17,white,true)
            row.isFocusable=true;row.isClickable=true
            row.contentDescription=label+if(active)", выбран" else ""
            row.put(photo,38,38,gap=12)
            row.put(name,0,-1,1f,14)
            if(active){
                row.put(title("✓ Выбран",14,green,true),90,-1)
                focus=row
            }
            fun drawRow(on:Boolean){
                row.background=box(if(on)white else grey,12)
                name.setTextColor(if(on)black else white)
                if(active)(row.getChildAt(2) as TextView).setTextColor(if(on)black else green)
            }
            drawRow(false)
            row.setOnFocusChangeListener{_,on->drawRow(on)}
            row.setOnClickListener{d.dismiss();selectProfile(a)}
            rows.put(row,-1,58,gap=6)
        }
        val add=button("＋   Добавить аккаунт",{d.dismiss();signIn()},16)
        body.put(add,-1,48,gap=12)
        body.put(button("Смотреть без аккаунта",{d.dismiss();pendingSection=null;selectProfile(null)},15),-1,46,gap=8)
        body.put(button("Гость без блокировщиков",{d.dismiss();pendingSection=null;guestSettings()},15),-1,46,gap=8)
        d.show()
        (focus ?: add).requestFocus()
    }
    private fun signIn(){
        val (d,body)=profileBox("Вход в YouTube",620)
        val row=stack()
        val qr=ImageView(host)
        row.put(qr,186,186)
        val note=stack(true)
        note.put(title("На телефоне откройте",15,dim),-1,28)
        note.put(title("yt.be/activate",22,white,true),-1,36)
        note.put(title("Введите код или наведите камеру",14,dim),-1,27)
        note.put(title("на QR-код и подтвердите вход.",14,dim),-1,27)
        val code=title("Получаем код…",23,white,true)
        note.put(code,-1,56)
        row.put(note,0,-2,1f,24)
        body.put(row,-1,206,gap=8)
        val hint=title("Не сообщайте код другим людям.",14,dim)
        body.put(hint,-1,36)
        val actions=stack()
        d.setOnCancelListener{pendingSection=null}
        val cancel=button("Отмена",{d.cancel()},15)
        val retry=button("Новый код",{d.dismiss();signIn()},15)
        actions.put(cancel,0,44,1f)
        actions.put(retry,0,44,1f,10)
        body.put(actions,-1,48,gap=6)
        d.show()
        cancel.requestFocus()
        fun fail(){
            qr.setImageDrawable(null)
            code.text="Вход не выполнен"
            hint.text="Проверьте интернет и VPN, затем запросите новый код."
            retry.requestFocus()
        }
        val sub=auth.signInObserve().subscribe(
            {value->host.runOnUiThread{
                if(!d.isShowing || profileDialog!==d)return@runOnUiThread
                val token=value.trim().replace(" ","-")
                if(!token.matches(Regex("[A-Za-z0-9-]{4,32}"))){fail();return@runOnUiThread}
                code.text=value
                runCatching{
                    val m=com.google.zxing.qrcode.QRCodeWriter().encode("https://youtube.com/qr/activate/"+token,com.google.zxing.BarcodeFormat.QR_CODE,384,384)
                    val pixels=IntArray(384*384){if(m[it%384,it/384])Color.BLACK else Color.WHITE}
                    qr.setImageBitmap(android.graphics.Bitmap.createBitmap(pixels,384,384,android.graphics.Bitmap.Config.ARGB_8888))
                }.onFailure{hint.text="Введите код на сайте с телефона."}
            }},
            {_->host.runOnUiThread{if(d.isShowing && profileDialog===d)fail()}},
            {host.runOnUiThread{
                if(!d.isShowing || profileDialog!==d)return@runOnUiThread
                if(accountList().isEmpty()){fail();return@runOnUiThread}
                d.dismiss()
                avatar()
                accounts(pendingSection)
            }})
        d.setOnDismissListener{
            sub.dispose()
            if(profileDialog===d)profileDialog=null
        }
    }
    private val tabs=HorizontalScrollView(host)
    private val feed=GridView(host)
    private val clips=ArrayList<Video>()
    private val seen=HashSet<String>()
    private var current=-1
    private val link=TextView(host)
    private val signal=TextView(host)
    private val details=TextView(host)
    private val selected=TextView(host)
    private val panel=LinearLayout(host)
    private val quick=LinearLayout(host)
    private val blank=TextView(host)
    private val shield=ImageView(host)
    private val stripe=View(host)
    private lateinit var toggle:TextView
    private lateinit var action:TextView
    private lateinit var home:TextView
    private lateinit var all:TextView
    private var chosen=""
    private var loaded=false
    private var muted=false
    private var lastStatus=""
    private var lastGood=false
    private var original:ViewGroup?=null
    private var oldFocus=0
    private val sectionLinks=mutableListOf<Pair<Int,TextView>>()
    private val filters=mutableListOf<Pair<Int,TextView>>()
    private fun box(fill:Int,r:Int=0,edge:Int=0,stroke:Int=1)=GradientDrawable().apply{
        setColor(fill);cornerRadius=u(r).toFloat()
        if(edge!=0)setStroke(u(stroke),edge)
    }
    private fun stack(vertical:Boolean=false)=LinearLayout(host).apply{
        orientation=if(vertical)VERTICAL else HORIZONTAL
        gravity=if(vertical)Gravity.START else Gravity.CENTER_VERTICAL
    }
    private fun LinearLayout.put(v:View,w:Int,h:Int,weight:Float=0f,gap:Int=0){
        addView(v,LinearLayout.LayoutParams(u(w),u(h),weight).apply{
            if(orientation==VERTICAL)topMargin=u(gap) else leftMargin=u(gap)
        })
    }
    private fun text(v:TextView,s:String,size:Int,c:Int=white,bold:Boolean=false):TextView=v.apply{
        text=s;setTextColor(c);setTextSize(TypedValue.COMPLEX_UNIT_PX,u(size).toFloat())
        gravity=Gravity.CENTER_VERTICAL;includeFontPadding=false
        typeface=Typeface.create(if(bold)"sans-serif-medium" else "sans-serif",Typeface.NORMAL)
        setSingleLine();ellipsize=TextUtils.TruncateAt.END
    }
    private fun title(s:String,size:Int,c:Int=white,bold:Boolean=false)=text(TextView(host),s,size,c,bold)
    private fun icon(key:String)=resources.getIdentifier("room_"+key,"drawable",host.packageName)
    private fun button(s:String,run:()->Unit,size:Int=14,key:String="",left:Boolean=false):TextView{
        val v=title(s,size,white,true)
        v.id=View.generateViewId()
        v.gravity=if(left)Gravity.START or Gravity.CENTER_VERTICAL else Gravity.CENTER
        v.isFocusable=true;v.isClickable=true
        v.setPadding(u(if(left)11 else 7),0,u(7),0)
        if(key.isNotEmpty()){
            val d=host.getDrawable(icon(key))!!.mutate()
            d.setBounds(0,0,u(19),u(19))
            v.setCompoundDrawables(d,null,null,null)
            v.compoundDrawablePadding=u(if(s.isBlank())0 else 11)
        }
        v.setOnClickListener{run()}
        v.setOnFocusChangeListener{_,focus->
            style(v)
            val f=if(focus)1.035f else 1f
            v.animate().scaleX(f).scaleY(f).setDuration(125).start()
        }
        style(v)
        return v
    }
    private fun style(v:TextView){
        val focus=v.hasFocus()
        val chip=v.tag=="chip"
        val active=v.isActivated
        val light=focus || chip && active
        val bg=when{
            light->white
            active->grey
            v.tag=="nav"->0
            v.tag=="on"->0xff163a2e.toInt()
            else->grey
        }
        v.background=box(bg,if(v.tag=="round")24 else 8,
            if(active && !chip && !focus)red else if(bg!=0 && !light)line else 0)
        v.setTextColor(if(light)black else white)
        v.compoundDrawables[0]?.setTint(if(light)black else white)
    }
    private fun nav(parent:LinearLayout,label:String,key:String,section:Int=-1,run:()->Unit):TextView{
        val v=button(label,run,14,key,true)
        v.tag="nav";style(v);parent.put(v,-1,35,gap=2)
        if(section!=-1)sectionLinks.add(section to v)
        return v
    }
    private fun openPanel(){host.startActivity(Intent(host,TvPanel::class.java))}
    private fun classic(){
        muted=true
        display(false)
        browse.refresh(true)
    }
    private fun go(section:Int){
        if(section in listOf(M.TYPE_SUBSCRIPTIONS,M.TYPE_USER_PLAYLISTS,M.TYPE_MY_VIDEOS) && selectedAccount()==null){
            accounts(section);return
        }
        muted=false
        if(section==current && visibility==VISIBLE){
            browse.refresh(false)
        }else browse.selectSection(section)
    }
    private fun top(){
        val header=stack()
        header.setPadding(u(16),0,u(22),0)
        put(header,-1,58)
        val menu=button("",{collapse(rail.visibility==VISIBLE)},16,"menu")
        menu.contentDescription="Скрыть или показать меню"
        header.put(menu,38,38)
        header.put(ImageView(host).apply{setImageResource(icon("play"))},32,26,gap=12)
        header.put(title(TvPanel.BRAND,18,white,true),218,-1,gap=8)
        header.put(View(host),0,1,1f)
        val search=button("Поиск",{SearchPresenter.instance(host).startSearch(null)},16,"search",true)
        search.tag="round";style(search);header.put(search,345,38)
        for((key,name) in listOf("mic" to "Голосовой поиск","reload" to "Обновить","bell" to "Уведомления","account" to "Аккаунт")){
            val v=button("",{when(key){
                "mic"->SearchPresenter.instance(host).startVoice()
                "reload"->browse.refresh(false)
                "bell"->{display(false);browse.selectSection(M.TYPE_NOTIFICATIONS)}
                else->accounts()
            }},14,key)
            v.contentDescription=name;v.tag="round";style(v)
            if(key=="reload")header.put(View(host),0,1,1f)
            if(key=="reload"){
                val time=TextClock(host).apply{
                    format24Hour="HH:mm";format12Hour="HH:mm"
                    setTextColor(white);gravity=Gravity.CENTER;setTextSize(TypedValue.COMPLEX_UNIT_PX,u(16).toFloat())
                }
                header.put(time,64,38,gap=6)
            }
            if(key=="account"){
                accountTitle.gravity=Gravity.END or Gravity.CENTER_VERTICAL
                accountTitle.setOnClickListener{accounts()}
                accountTitle.isFocusable=false
                header.put(accountTitle,112,38,gap=8)
                val holder=FrameLayout(host)
                holder.addView(v,FrameLayout.LayoutParams(-1,-1))
                portrait.isFocusable=false
                holder.addView(portrait,FrameLayout.LayoutParams(u(30),u(30),Gravity.CENTER))
                header.put(holder,38,38,gap=10)
            }else header.put(v,38,38,gap=10)
        }
        put(View(host).apply{setBackgroundColor(line)},-1,1)
    }
    private fun sidebar(body:LinearLayout){
        mini.orientation=VERTICAL
        mini.setPadding(u(8),u(14),u(8),0)
        body.put(mini,62,-1)
        fun compact(key:String,s:String,fn:()->Unit){
            val v=button("",fn,14,key)
            v.contentDescription=s;mini.put(v,-1,40,gap=5)
        }
        compact("shield","VPN"){openPanel()}
        compact("official","YouTube Premium в приложении Google"){official(false)}
        compact("musicapp","YouTube Music в приложении Google"){official(true)}
        compact("account","Аккаунты"){accounts()}
        compact("home","Главная"){go(M.TYPE_HOME)}
        compact("short","Короткие видео"){go(M.TYPE_SHORTS)}
        compact("subs","Подписки"){go(M.TYPE_SUBSCRIPTIONS)}
        compact("library","Плейлисты"){go(M.TYPE_USER_PLAYLISTS)}
        compact("history","История"){go(M.TYPE_HISTORY)}
        compact("block","Блокировка рекламы"){adSettings()}
        compact("settings","Настройки"){options()}
        compact("menu","Развернуть"){collapse(false);home.requestFocus()}
        body.put(rail,222,-1)
        body.put(View(host).apply{setBackgroundColor(line)},1,-1)
        rail.isVerticalScrollBarEnabled=false
        val links=stack(true)
        links.setPadding(u(12),u(10),u(12),u(16))
        rail.addView(links,FrameLayout.LayoutParams(-1,-2))
        nav(links,"VPN","shield"){openPanel()}
        nav(links,"YouTube Premium","official"){official(false)}
        nav(links,"YouTube Music","musicapp"){official(true)}
        accountEntry=nav(links,"Войти в YouTube","account"){accounts()}
        home=nav(links,"Главная","home",M.TYPE_HOME){go(M.TYPE_HOME)}
        nav(links,"Короткие видео","short",M.TYPE_SHORTS){go(M.TYPE_SHORTS)}
        nav(links,"Подписки","subs",M.TYPE_SUBSCRIPTIONS){go(M.TYPE_SUBSCRIPTIONS)}
        nav(links,"Плейлисты","library",M.TYPE_USER_PLAYLISTS){go(M.TYPE_USER_PLAYLISTS)}
        nav(links,"История","history",M.TYPE_HISTORY){go(M.TYPE_HISTORY)}
        val vpn=stack(true)
        vpn.setPadding(u(9),u(7),u(9),u(9))
        vpn.background=box(0xff202020.toInt(),10,line)
        links.put(vpn,-1,-2,gap=10)
        val row=stack()
        row.put(ImageView(host).apply{setImageResource(icon("shield"))},20,20)
        row.put(title("Сервис VPN",14,white,true),0,29,1f,8)
        vpn.put(row,-1,29)
        vpn.put(View(host).apply{setBackgroundColor(line)},-1,1,gap=4)
        vpn.put(text(signal,"",14,white,true),-1,26,gap=4)
        vpn.put(text(selected,"",12,dim),-1,20)
        vpn.put(title("Быстрый выбор",12,dim,true),-1,22,gap=5)
        quick.orientation=VERTICAL
        vpn.put(quick,-1,-2)
        vpn.put(button("Все серверы",{openPanel()},13),-1,30,gap=4)
        toggle=button("Подключить",{switch(true)},13)
        vpn.put(toggle,-1,30,gap=5)
        nav(links,"Ваши видео","library",M.TYPE_MY_VIDEOS){go(M.TYPE_MY_VIDEOS)}
        nav(links,"Блокировка рекламы","block"){adSettings()}
        nav(links,"Настройки","settings"){options()}
        nav(links,"Обновить приложение","reload"){host.startActivity(Intent(host,Updates::class.java).putExtra("check",true))}
        nav(links,"Все разделы","menu"){classic()}
    }
    private fun mainPanel(body:LinearLayout){
        val area=stack(true)
        body.put(area,0,-1,1f)
        area.setPadding(u(24),u(22),u(24),0)
        panel.gravity=Gravity.CENTER_VERTICAL
        panel.setPadding(0,0,u(17),0)
        area.put(panel,-1,92)
        panel.put(stripe,5,80)
        shield.setImageResource(icon("shield"));panel.put(shield,39,43,gap=20)
        val lines=stack(true)
        lines.gravity=Gravity.CENTER_VERTICAL
        lines.put(text(link,"",21,white,true),-1,31)
        lines.put(text(details,"",13,dim),-1,23)
        panel.put(lines,0,-1,1f,14)
        action=button("Подключить",{switch(true)})
        panel.put(action,145,38,gap=10)
        panel.put(button("Сменить сервер",{openPanel()}),159,38,gap=10)
        tabs.isHorizontalScrollBarEnabled=false
        area.put(tabs,-1,35,gap=20)
        val chips=stack()
        tabs.addView(chips,FrameLayout.LayoutParams(-2,-1))
        for((s,id) in listOf("Все" to M.TYPE_HOME,"В тренде" to M.TYPE_TRENDING,"Игры" to M.TYPE_GAMING,
            "Музыка" to M.TYPE_MUSIC,"В эфире" to M.TYPE_LIVE,"Спорт" to M.TYPE_SPORTS,"Новости" to M.TYPE_NEWS,
            "Технологии" to -1,"Подкасты" to -1,"Фильмы" to -1)){
            val v=button(s,{if(id<0)SearchPresenter.instance(host).startSearch(s) else go(id)})
            v.tag="chip";style(v);v.setPadding(u(13),0,u(13),0)
            if(filters.isEmpty())all=v
            chips.put(v,-2,34,gap=if(filters.isEmpty())0 else 10)
            filters.add(id to v)
        }
        val slot=FrameLayout(host)
        area.put(slot,-1,0,1f,17)
        slot.addView(feed,FrameLayout.LayoutParams(-1,-1))
        text(blank,"Загружаем видео…",16,dim)
        blank.gravity=Gravity.CENTER;blank.setSingleLine(false)
        slot.addView(blank,FrameLayout.LayoutParams(-1,-1))
        feed.emptyView=blank
        feed.numColumns=columns
        feed.horizontalSpacing=u(12);feed.verticalSpacing=u(19)
        feed.stretchMode=GridView.STRETCH_COLUMN_WIDTH
        feed.isVerticalScrollBarEnabled=false
        feed.setSelector(android.graphics.drawable.ColorDrawable(0))
        feed.adapter=cards
        feed.setOnItemClickListener{_,_,i,_->clips.getOrNull(i)?.let{remembered=i;savedSection=current;savedVideo=it.videoId;savedY=feed.selectedView?.top ?: 0;browse.onVideoItemClicked(it)}}
        feed.setOnItemLongClickListener{_,_,i,_->clips.getOrNull(i)?.let{browse.onVideoItemLongClicked(it)};true}
        feed.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:AdapterView<*>?){}
            override fun onItemSelected(parent:AdapterView<*>?,v:View?,i:Int,id:Long){
                if(feed.hasFocus())clips.getOrNull(i)?.let{
                    browse.onVideoItemSelected(it)
                    if(i>=clips.size-4 && clips.size>=8 && clips.size!=lastPage){
                        lastPage=clips.size
                        browse.onScrollEnd(it)
                    }
                }
            }
        }
        feed.setOnKeyListener{_,code,e->
            if(e.action!=KeyEvent.ACTION_DOWN)false
            else if(code==KeyEvent.KEYCODE_DPAD_LEFT && feed.selectedItemPosition%columns==0) (if(rail.visibility==VISIBLE)home else mini.getChildAt(4)).requestFocus()
            else if(code==KeyEvent.KEYCODE_DPAD_UP && feed.selectedItemPosition<columns)
                (filters.firstOrNull{it.first==current}?.second ?: all).requestFocus()
            else false
        }
    }
    private var lastPage=-1
    private inner class Tile:LinearLayout(host){
        val image=ImageView(host)
        val stamp=title("",12,white,true)
        val name=title("",15,white,true)
        val meta=title("",12,dim)
        val bar=View(host)
        val frame=FrameLayout(host)
        init{
            orientation=VERTICAL
            val border=StateListDrawable()
            border.addState(intArrayOf(android.R.attr.state_selected),box(0,11,white,3))
            border.addState(intArrayOf(android.R.attr.state_pressed),box(0,11,white,3))
            border.addState(intArrayOf(),box(0))
            foreground=border
            setPadding(u(3),u(3),u(3),u(3))
            frame.background=box(grey,9)
            frame.clipToOutline=true
            image.scaleType=ImageView.ScaleType.CENTER_CROP
            frame.addView(image,FrameLayout.LayoutParams(-1,-1))
            stamp.background=box(0xe5000000.toInt(),4)
            stamp.setPadding(u(5),0,u(5),0)
            frame.addView(stamp,FrameLayout.LayoutParams(-2,u(20),Gravity.BOTTOM or Gravity.END).apply{
                rightMargin=u(6);bottomMargin=u(6)
            })
            bar.setBackgroundColor(red)
            frame.addView(bar,FrameLayout.LayoutParams(0,u(3),Gravity.BOTTOM))
            put(frame,-1,uBase())
            name.setSingleLine(false);name.maxLines=2;name.gravity=Gravity.TOP
            name.ellipsize=TextUtils.TruncateAt.END
            put(name,-1,38,gap=8)
            put(meta,-1,20)
        }
        private fun uBase()=if(rail.visibility==VISIBLE)133 else 164
        fun bind(video:Video){
            val w=((feed.width-u(12)*(columns-1))/columns-u(6)).coerceAtLeast(u(120))
            frame.layoutParams=frame.layoutParams.apply{height=w*9/16}
            bar.layoutParams=bar.layoutParams.apply{width=(w*video.percentWatched.coerceIn(0f,100f)/100f).toInt()}
            stamp.text=if(video.isLive)"В ЭФИРЕ" else video.badge.orEmpty()
            stamp.visibility=if(stamp.text.isEmpty())GONE else VISIBLE
            name.text=video.getTitle();meta.text=video.getSecondTitle()
            Glide.with(host).load(video.getCardImageUrl()).override(if(columns==5)360 else 480,if(columns==5)203 else 270).centerCrop().into(image)
        }
    }
    private val cards=object:BaseAdapter(){
        override fun getCount()=clips.size
        override fun getItem(i:Int)=clips[i]
        override fun getItemId(i:Int)=i.toLong()
        override fun getView(i:Int,old:View?,parent:ViewGroup):View{
            val tile=old as? Tile ?: Tile()
            tile.bind(clips[i]);return tile
        }
    }
    init{
        orientation=VERTICAL;setBackgroundColor(black)
        visibility=GONE
        top()
        val body=stack()
        put(body,-1,0,1f)
        sidebar(body);mainPanel(body);collapse(prefs.getBoolean("mini",false))
    }
    fun mount(){
        val content=host.findViewById<FrameLayout>(android.R.id.content)
        original=content.getChildAt(0) as? ViewGroup
        oldFocus=original?.descendantFocusability ?: ViewGroup.FOCUS_AFTER_DESCENDANTS
        content.addView(this,FrameLayout.LayoutParams(-1,-1))
        syncScreen()
    }
    private fun supported(id:Int)=sectionLinks.any{it.first==id} || filters.any{it.first==id && id>=0}
    fun syncScreen(){
        val section=browse.currentSection ?: return
        val id=section.id
        if(current!=id){
            current=id
            reset()
            if(id==M.TYPE_HOME)muted=false
        }
        display(!muted && supported(id))
        sectionLinks.forEach{(n,v)->v.isActivated=n==id || n==M.TYPE_HOME && filters.any{it.first==id};style(v)}
        filters.forEach{(n,v)->v.isActivated=n==id;style(v)}
    }
    private fun display(on:Boolean){
        val root=original ?: return
        if(on==(visibility==VISIBLE))return
        root.descendantFocusability=if(on)ViewGroup.FOCUS_BLOCK_DESCENDANTS else oldFocus
        root.alpha=if(on)0f else 1f
        root.importantForAccessibility=if(on)IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        visibility=if(on)VISIBLE else GONE
        if(on){
            refreshServers()
            post{if(visibility==VISIBLE){if(clips.isEmpty())home.requestFocus() else feed.requestFocus()}}
        }else root.requestFocus()
    }
    private val timeout=Runnable{if(clips.isEmpty())blank.text="Видео не загрузились. Проверьте VPN и нажмите «Обновить» вверху."}
    private fun reset(){
        clips.clear();seen.clear();lastPage=-1
        cards.notifyDataSetChanged()
        blank.text="Загружаем видео…"
        removeCallbacks(timeout);postDelayed(timeout,12000)
    }
    fun accept(group:VideoGroup?){
        syncScreen()
        if(group==null || !supported(current))return
        if(group.section!=null && group.section.id!=current)return
        if(group.action==VideoGroup.ACTION_REPLACE)reset()
        val items=group.videos ?: return
        val first=clips.isEmpty()
        if(group.action==VideoGroup.ACTION_REMOVE || group.action==VideoGroup.ACTION_REMOVE_AUTHOR){
            clips.removeAll(items.toSet())
            seen.clear();clips.mapNotNullTo(seen){it.videoId}
        }else if(group.action!=VideoGroup.ACTION_SYNC){
            for(item in items){
                if(clips.size>=500)break
                if(item==null || item.getTitle().isNullOrBlank())continue
                val id=item.videoId ?: item.playlistId ?: item.channelId ?: item.getTitle()
                if(seen.add(id))clips.add(item)
            }
        }
        cards.notifyDataSetChanged()
        restorePosition()
        if(first && clips.isNotEmpty() && home.hasFocus())post{if(home.hasFocus())feed.requestFocus()}
    }
    fun back():Boolean{
        if(visibility!=VISIBLE)return false
        if(!rail.hasFocus()){
            collapse(false);home.requestFocus();return true
        }
        if(current!=M.TYPE_HOME){go(M.TYPE_HOME);return true}
        return false
    }
    private var consentEpoch=-1L
    private fun switch(start:Boolean){
        if(!start){
            Tunnel.stop(host);paintVpn();return
        }
        if(!loaded || chosen.isBlank()){openPanel();return}
        connect()
    }
    private fun connect(){
        consentEpoch=Tunnel.epoch
        val consent=VpnService.prepare(host)
        if(consent==null)Tunnel.command(host,"CONNECT") else host.startActivityForResult(consent,7182)
    }
    fun allowed(){if(consentEpoch==Tunnel.epoch && VpnService.prepare(host)==null)Tunnel.command(host,"CONNECT")}
    private fun startServer(id:String){
        val ticket=Tunnel.epoch
        TvPanel.serial.execute{
            val ok=runCatching{
                val db=Vault.load(host)
                require(db.nodes().any{it.getString("id")==id})
                Vault.save(host,db.put("selected",id))
            }.isSuccess
            host.runOnUiThread{
                if(!host.isFinishing && !host.isDestroyed){
                    if(ok){refreshServers();if(ticket==Tunnel.epoch)connect()}else openPanel()
                }
            }
        }
    }
    private fun refreshServers(){
        TvPanel.serial.execute{
            val db=runCatching{Vault.load(host)}.getOrNull()
            val node=db?.chosen()
            val fav=db?.optJSONArray("stars")
            val picks=(0 until (fav?.length() ?: 0)).map{fav!!.optString(it)}.toSet()
            val choices=db?.nodes().orEmpty().filter{it.optString("id")!=node?.optString("id")}
                .sortedWith(compareBy<JSONObject>({it.optString("id") !in picks},{it.optLong("ms",-1).takeIf{d->d>=0} ?: Long.MAX_VALUE})).take(3)
            host.runOnUiThread{
                if(!host.isDestroyed){
                    loaded=true
                    chosen=node?.optString("name").orEmpty()
                    selected.text=chosen.ifBlank{"Сервер не выбран"}
                    val focus=quick.hasFocus()
                    quick.removeAllViews()
                    for(n in choices){
                        val v=button(TvExtras.region(n.optString("name"))+n.optString("name"),{startServer(n.getString("id"))},12,"",true)
                        v.tag="nav";style(v);quick.put(v,-1,26)
                    }
                    if(focus)quick.getChildAt(0)?.requestFocus()
                    lastStatus=""
                    paintVpn()
                }
            }
        }
    }
    private fun paintVpn(){
        val raw=Tunnel.status()
        if(raw==lastStatus)return
        lastStatus=raw
        val good=raw.startsWith("Подключён")
        val off=raw=="Отключён"
        val accent=if(good)green else if(off)dim else 0xffffbf58.toInt()
        val msg=if(good)"ПОДКЛЮЧЁН" else if(off)"ОТКЛЮЧЁН" else if(raw==Tunnel.STOPPING)"ОТКЛЮЧЕНИЕ" else "ПРОВЕРКА"
        link.text="VPN   •   "+msg;link.setTextColor(accent)
        signal.text="●  "+msg;signal.setTextColor(accent)
        details.text=if(off)chosen.ifBlank{"Добавьте подписку или выберите сервер"} else
            (Tunnel.server().ifBlank{chosen}.take(22)+"   ·   ")+
            (if(Tunnel.ms()>=0)TvExtras.latency(Tunnel.ms())+" "+Tunnel.ms()+" мс   ·   " else "")+raw.removePrefix("Подключён · ")
        panel.background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(if(good)0xff10352b.toInt() else 0xff222222.toInt(),0xff1d1d1d.toInt())).apply{
            cornerRadius=u(11).toFloat();setStroke(u(1),if(good)0xff2e604c.toInt() else line)
        }
        shield.setColorFilter(accent);stripe.background=box(accent,4)
        action.text=when{
            raw==Tunnel.STOPPING->"Отключение…"
            !off->"Отключить"
            chosen.isBlank()->"Открыть VPN"
            else->"Подключить"
        }
        for(v in listOf(action,toggle))v.setOnClickListener{
            if(raw!=Tunnel.STOPPING)switch(off)
        }
        toggle.text=action.text;action.tag=if(good)"on" else "";style(action)
        if(good && !lastGood && clips.isEmpty() && visibility==VISIBLE)browse.refresh(false)
        lastGood=good
    }
    private val pulse=object:Runnable{
        override fun run(){
            if(!isAttachedToWindow)return
            if(visibility==VISIBLE)paintVpn()
            postDelayed(this,500)
        }
    }
    fun resumeScreen(){
        syncScreen()
        updateProfile();restorePosition()
        refreshServers()
        removeCallbacks(pulse);post(pulse)
    }
    fun pauseScreen(){
        removeCallbacks(pulse)
        Glide.get(host).trimMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
    }
}
