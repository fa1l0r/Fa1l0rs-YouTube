package com.fa1l0r.youtube

import android.app.*
import android.content.*
import android.net.*
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import android.os.*
import com.v2ray.ang.core.CoreNativeManager
import libv2ray.*

const val PROBE="https://www.gstatic.com/generate_204"

object Tunnel {
    private const val ACTION="com.fa1l0r.youtube.TUNNEL"
    const val STOPPING="Отключение…"
    const val OFF="Отключён"
    @Volatile private var last=0L
    @Volatile private var endpoint=""
    @Volatile private var delay=-1L
    @Volatile private var message=OFF
    @Volatile var epoch=0L
        private set
    private var context:Context?=null
    private val ui=Handler(Looper.getMainLooper())
    private var stopping=false
    private var confirmed=false
    private var stoppedAt=0L
    fun server()=if(status()==OFF)"" else endpoint
    fun ms()=if(status()==OFF)-1L else delay
    fun locked(c:Context)=c.noBackupFilesDir.resolve("vpn.manual-stop").exists()
    fun unlock(c:Context){c.noBackupFilesDir.resolve("vpn.manual-stop").delete()}
    private fun state(s:String,server:String="",ms:Long=-1){
        message=s;endpoint=server;delay=ms;last=SystemClock.elapsedRealtime()
    }
    private fun present()=context?.let{runCatching{TvExtras.vpn(it)!=null}.getOrDefault(false)} ?: false
    @JvmStatic fun status():String{
        if(SystemClock.elapsedRealtime()-last>6500 && !stopping)
            state(if(present())"VPN активен · нет ответа службы" else OFF)
        return message
    }
    private fun checkStop(ticket:Long){
        if(!stopping || ticket!=epoch)return
        val age=SystemClock.elapsedRealtime()-stoppedAt
        if(!present() && (confirmed || age>=5000)){
            stopping=false
            state(OFF)
        }else if(age>8500){
            stopping=false
            state("VPN ещё активен · повторите отключение")
        }else ui.postDelayed({checkStop(ticket)},250)
    }
    @JvmStatic fun watch(c:Context){
        context=c.applicationContext
        c.registerReceiver(object:BroadcastReceiver(){
            override fun onReceive(c:Context,i:Intent){
                val s=i.getStringExtra("status") ?: return
                if(stopping && s==OFF){confirmed=true;return}
                if(stopping || (locked(c) && s!=OFF))return
                if(s==OFF && present())return
                state(s,i.getStringExtra("endpoint").orEmpty(),i.getLongExtra("ms",-1))
            }
        },IntentFilter(ACTION),c.packageName+".ACCESS_VIDEO_DATA",null,Context.RECEIVER_NOT_EXPORTED)
    }
    fun report(c:Context,s:String,server:String="",ms:Long=-1){
        c.sendBroadcast(Intent(ACTION).setPackage(c.packageName).putExtra("status",s).putExtra("endpoint",server).putExtra("ms",ms),c.packageName+".ACCESS_VIDEO_DATA")
    }
    fun stop(c:Context){
        if(stopping)return
        epoch++
        val ticket=epoch
        confirmed=false
        stopping=true
        stoppedAt=SystemClock.elapsedRealtime()
        state(STOPPING)
        runCatching{c.noBackupFilesDir.resolve("vpn.manual-stop").createNewFile()}
        try{
            c.startForegroundService(Intent(c,TvService::class.java).setAction("STOP"))
        }catch(e:Exception){
            c.stopService(Intent(c,TvService::class.java))
        }
        ui.postDelayed({checkStop(ticket)},500)
    }
    fun command(c:Context,what:String){
        if(what=="STOP"){stop(c);return}
        if(stopping){
            android.widget.Toast.makeText(c,"Дождитесь отключения VPN",android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if(what=="CONNECT"){
            unlock(c)
            state("Подключение…")
        }else if(locked(c))return
        runCatching{c.startForegroundService(Intent(c,TvService::class.java).setAction(what))}
            .onFailure{android.widget.Toast.makeText(c,"Android не разрешил запуск службы",android.widget.Toast.LENGTH_SHORT).show()}
    }
    @JvmStatic fun auto(c:Context,key:String){
        if(!locked(c) && c.getSharedPreferences("auto",0).getBoolean(key,false) && VpnService.prepare(c)==null)
            command(c,"AUTO")
    }
}
class Boot:BroadcastReceiver(){
    override fun onReceive(c:Context,i:Intent){
        if(i.action==Intent.ACTION_BOOT_COMPLETED)Tunnel.auto(c,"boot")
    }
}

class TvService:VpnService(),CoreCallbackHandler {
    private val worker=HandlerThread("Xray")
    private lateinit var bg:Handler
    private var core:CoreController?=null
    private var tun:ParcelFileDescriptor?=null
    @Volatile private var active=false
    private var retries=0
    private val cm by lazy {getSystemService(ConnectivityManager::class.java)}
    private var uplink:Network?=null
    @Volatile private var generation=0
    private var probing=false
    private val tests=Executors.newSingleThreadExecutor()
    private var result="Туннель запущен"
    private var stage="Запуск"

    @Volatile private var endpoint=""
    @Volatile private var delay=-1L
    private var activeId=""
    private var alternate=""
    private var attempts=0
    private var lastSwitch=0L
    private var lastDownload=0L
    private var checkingBackup=false
    private var cursor=0
    private var allowBackup=true
    private fun tryNext(){
        val now=SystemClock.elapsedRealtime()
        if(!allowBackup || checkingBackup || uplink==null || now-lastDownload<25000 ||
            (lastSwitch!=0L && now-lastSwitch<120000))return
        val token=generation
        val current=activeId
        val offset=cursor
        checkingBackup=true
        tests.execute{
            val target=runCatching{
                val db=Vault.load(this)
                val stars=db.optJSONArray("stars")
                val ids=(0 until (stars?.length() ?: 0)).map{stars!!.getString(it)}.toSet()
                val nodes=db.nodes().filter{it.optString("id")!=current}.sortedWith(compareBy(
                    {it.optString("id") !in ids},{it.optLong("ms",-1).takeIf{d->d>=0} ?: Long.MAX_VALUE}))
                var win=""
                for(i in 0 until minOf(3,nodes.size)){
                    if(generation!=token || !active)break
                    val candidate=nodes[(offset+i)%nodes.size]
                    val ok=runCatching{
                        val config=Imports.config(this,candidate,true)
                        CoreNativeManager.measureOutboundDelay(config,"https://www.youtube.com/generate_204")>=0
                    }.getOrDefault(false)
                    if(ok){win=candidate.getString("id");break}
                }
                win
            }.getOrDefault("")
            bg.post{
                checkingBackup=false
                if(token==generation && active && allowBackup && attempts>=3 && SystemClock.elapsedRealtime()-lastDownload>25000){
                    cursor+=3
                    if(target.isNotEmpty()){
                        alternate=target
                        lastSwitch=SystemClock.elapsedRealtime()
                        bg.removeCallbacks(checker)
                        bg.removeCallbacks(restart)
                        connect()
                    }
                }
            }
        }
    }
    private val listener=object:ConnectivityManager.NetworkCallback(){
        override fun onLost(network:Network){
            if(active && network==uplink){
                generation++
                uplink=null
                state="Ожидание сети ТВ"
                bg.removeCallbacks(checker)
                bg.removeCallbacks(restart)
                bg.postDelayed(restart,1200)
            }
        }
        override fun onAvailable(network:Network){
            if(active && uplink==null){
                bg.removeCallbacks(restart)
                bg.postDelayed(restart,400)
            }
        }
    }
    private fun physicalNetwork():Network? = cm.allNetworks.filter { n->
        val caps=cm.getNetworkCapabilities(n)
        caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }.maxByOrNull { n->
        val caps=cm.getNetworkCapabilities(n)
        (if(caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true)4 else 0)+
            (if(caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)==true)2 else 1)
    }
    private fun request(net:Network,url:String):String{
        return try{
            val conn=net.openConnection(java.net.URL(url),java.net.Proxy.NO_PROXY) as HttpsURLConnection
            try {
                conn.connectTimeout=5000
                conn.readTimeout=5000
                conn.instanceFollowRedirects=false
                conn.useCaches=false
                conn.setRequestProperty("Connection","close")
                when(val code=conn.responseCode){
                    204->"OK"
                    else->"HTTP "+code
                }
            }finally{conn.disconnect()}
        }catch(e:Exception){TunnelHealth.reason(e)}
    }
    private fun probe(){
        if(probing)return
        probing=true
        val token=generation
        tests.execute {
            var elapsed=-1L
            val report=try {
                // Use the VPN's network explicitly, even though Xray itself is on the physical link.
                val net=cm.allNetworks.firstOrNull { n->
                    val caps=cm.getNetworkCapabilities(n)
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true &&
                        cm.getLinkProperties(n)?.linkAddresses?.any {it.address.hostAddress=="10.30.0.2"}==true
                }
                if(net==null)"Сеть VPN не найдена"
                else {
                    var start=SystemClock.elapsedRealtime()
                    val yt=request(net,"https://www.youtube.com/generate_204")
                    if(yt!="OK")start=SystemClock.elapsedRealtime()
                    val backup=if(yt=="OK")"" else request(net,"https://cp.cloudflare.com/generate_204")
                    if(yt=="OK" || backup=="OK")elapsed=SystemClock.elapsedRealtime()-start
                    TunnelHealth.summary(yt,backup)
                }
            }catch(e:Exception){"Тест VPN · "+TunnelHealth.reason(e)}
            bg.post {
                if(token==generation && active && uplink!=null){
                    probing=false
                    delay=elapsed
                    if(elapsed>=0){attempts=0;cursor=0}else if(!report.contains("не найдена")){
                        attempts++
                        if(attempts>=3)tryNext()
                    }
                    result=report
                    state=report
                }
            }
        }
    }
    companion object {
        @Volatile private var owner:TvService?=null
        private var installed=false
        @Synchronized private fun register(service:TvService){
            owner=service
            if(!installed){
                Libv2ray.installTvProtector { fd -> owner?.protect(fd)==true }
                installed=true
            }
        }
    }
    private var ticks=0
    private var lastTime=0L
    @Volatile private var state="Подключение…"
    private val beat=Handler(Looper.getMainLooper())
    private val pulse=object:Runnable{
        override fun run(){Tunnel.report(this@TvService,state,endpoint,delay);beat.postDelayed(this,2000)}
    }
    override fun startup()=0L
    override fun shutdown()=0L
    override fun onEmitStatus(l:Long,s:String?)=0L

    override fun onCreate(){
        super.onCreate()
        worker.start()
        bg=Handler(worker.looper)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("vpn","VPN",NotificationManager.IMPORTANCE_LOW))
        val pi=PendingIntent.getActivity(this,0,Intent(this,TvPanel::class.java),PendingIntent.FLAG_IMMUTABLE)
        startForeground(61,Notification.Builder(this,"vpn").setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("Fa1l0r’s YouTube · VPN").setContentIntent(pi).setOngoing(true).build())
        cm.registerNetworkCallback(NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),listener,bg)
        beat.post(pulse)
    }
    @Volatile private var closing=false
    private var finished=false
    private var stopId=0
    private fun beginStop(id:Int=0){
        if(id!=0)stopId=id
        if(closing)return
        closing=true
        active=false
        generation++
        beat.removeCallbacks(pulse)
        state=Tunnel.STOPPING
        Tunnel.report(this,state)
        runCatching{cm.unregisterNetworkCallback(listener)}
        tests.shutdownNow()
        bg.removeCallbacksAndMessages(null)
        // Android may keep a VpnService bound as long as its interface exists.
        // Release the native loop and TUN here, independently of onDestroy().
        bg.postAtFrontOfQueue{
            closeCore()
            if(owner===this)owner=null
            runCatching{cm.bindProcessToNetwork(null)}
            worker.quit()
            beat.post{finishStop(0)}
        }
        beat.postDelayed({finishStop(16)},4000)
    }
    private fun finishStop(pass:Int){
        if(finished)return
        val gone=runCatching{TvExtras.vpn(this)==null}.getOrDefault(false)
        if(!gone && pass<16){
            beat.postDelayed({finishStop(pass+1)},150)
            return
        }
        finished=true
        stopForeground(STOP_FOREGROUND_REMOVE)
        if(stopId!=0)stopSelfResult(stopId) else stopSelf()
        if(gone)Tunnel.report(this,Tunnel.OFF)
        // A hung native thread can retain a duplicated tun fd. Only the dedicated
        // VPN process may be retired, never the TV UI or playback process.
        if(pass>=16 && Application.getProcessName()==packageName+":vpn" &&
            (owner==null || owner===this) && (Tunnel.locked(this) || !gone)){
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
        val action=i?.action
        if(action=="STOP" || closing || Tunnel.locked(this)){
            beginStop(id)
            return START_NOT_STICKY
        }
        if(action=="OPTIONS" || action=="TEST"){
            if(!active){beginStop(id);return START_NOT_STICKY}
            bg.post{
                if(!active || closing)return@post
                if(action=="OPTIONS")allowBackup=runCatching{Vault.load(this).optBoolean("failover",true)}.getOrDefault(false)
                else if(core?.isRunning==true){
                    result="Повторный тест…"
                    if(!probing)probe()
                }
            }
            return START_STICKY
        }
        if(action=="AUTO" && active)return START_STICKY
        active=true
        bg.post {
            if(!active || closing)return@post
            if(action=="CONNECT"){alternate="";lastSwitch=0;cursor=0}
            retries=0
            bg.removeCallbacks(restart)
            bg.removeCallbacks(checker)
            connect()
        }
        return START_STICKY
    }
    private fun closeCore(){
        runCatching{core?.stopLoop()}
        runCatching{tun?.close()}
        tun=null
    }
    private fun connect(){
        if(!active)return
        generation++
        probing=false
        state="Подключение…"
        stage="Сеть ТВ"
        try {
            if(prepare(this)!=null || Tunnel.locked(this)){beat.post{beginStop()};return}
            val net=physicalNetwork()
            if(net==null){
                uplink=null
                state="Ожидание Wi-Fi или Ethernet"
                bg.removeCallbacks(restart)
                bg.postDelayed(restart,5000)
                return
            }
            check(Application.getProcessName().endsWith(":vpn"))
            check(cm.bindProcessToNetwork(net))
            uplink=net
            closeCore()
            stage="Профиль"
            val db=Vault.load(this)
            allowBackup=db.optBoolean("failover",true)
            val node=db.nodes().firstOrNull{it.optString("id")==alternate} ?: db.chosen() ?: run {beat.post{beginStop()};return}
            activeId=node.getString("id")
            endpoint=node.optString("name").take(50)
            delay=-1
            attempts=0
            val config=Imports.config(this,node,false,node.optBoolean("secureDns",true))
            if(core==null){
                CoreNativeManager.initCoreEnv(this)
                register(this)
                core=CoreNativeManager.newCoreController(this)
            }
            stage="Создание VPN"
            if(!active || closing || Tunnel.locked(this))return
            tun=Builder().setSession("Fa1l0r’s YouTube").setMtu(1400)
                .setUnderlyingNetworks(arrayOf(net))
                .addAddress("10.30.0.2",30).addRoute("0.0.0.0",0)
                .addDnsServer("1.1.1.1").addDnsServer("8.8.8.8").setMetered(false)
                .establish() ?: error("VPN")
            stage="Xray"
            if(!active || closing){closeCore();return}
            core!!.startLoop(config,tun!!.fd)
            check(core!!.isRunning)
            state="Туннель запущен"
            ticks=0
            result="Туннель запущен"
            retries=0
            lastTime=SystemClock.elapsedRealtime()
            bg.postDelayed(checker,2000)
        }catch(e:Exception){retry(e)}
    }
    private fun retry(e:Exception){
        generation++
        closeCore()
        if(!active || closing)return
        state=stage+" · "+TunnelHealth.reason(e)+" · повтор"
        bg.removeCallbacks(checker)
        bg.removeCallbacks(restart)
        bg.postDelayed(restart,2000L shl minOf(retries++,4))
    }
    private val restart=Runnable {connect()}
    private val checker=object:Runnable{
        override fun run(){
            if(!active)return
            try {
                val ctrl=core!!
                check(ctrl.isRunning)
                if(ticks++%(if(attempts>0)8 else 30)==0){
                    probe()
                }
                var up=0L
                var down=0L
                for(line in ctrl.queryAllOutboundTrafficStats().split(';')){
                    val p=line.split(',')
                    if(p.size!=3)continue
                    val n=p[2].toLongOrNull() ?: continue
                    if(p[1]=="uplink")up+=n else down+=n
                }
                val now=SystemClock.elapsedRealtime()
                if(down>65536)lastDownload=now
                val dt=maxOf(1L,now-lastTime)
                lastTime=now
                state=result+"   ↓ "+down/dt+"   ↑ "+up/dt+" кБ/с"
                bg.postDelayed(this,2000)
            }catch(e:Exception){retry(e)}
        }
    }
    override fun onRevoke(){beat.post{beginStop()}}
    override fun onDestroy(){
        beginStop()
        super.onDestroy()
    }
}
