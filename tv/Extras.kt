package com.fa1l0r.youtube

import android.app.*
import android.app.job.*
import android.content.*
import android.graphics.Color
import android.net.*
import android.os.*
import android.view.*
import android.widget.*
import org.json.*
import java.util.Locale
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

object TvExtras {
    fun flag(country:String):String{
        val cc=country.uppercase(Locale.ROOT)
        if(!cc.matches(Regex("[A-Z]{2}")))return ""
        return cc.map{String(Character.toChars(127397+it.code))}.joinToString("")
    }
    private val regions=Locale.getISOCountries().flatMap{iso->
        listOf(Locale.ENGLISH,Locale("ru")).map{Locale("",iso).getDisplayCountry(it).lowercase(Locale.ROOT) to iso}
    }.sortedByDescending{it.first.length}
    fun region(name:String):String{
        if(name.codePoints().anyMatch{it in 127462..127487})return ""
        val code=Regex("(?:^|\\s|\\[)([A-Z]{2})(?=\\s|[-_\\]]|$)").find(name)?.groupValues?.get(1)
        if(code!=null && code in Locale.getISOCountries())return flag(code)+" "
        val text=name.lowercase(Locale.ROOT)
        val match=regions.firstOrNull{it.first.length>3 && text.contains(it.first)} ?: return ""
        return flag(match.second)+" "
    }
    fun latency(value:Long)=when{
        value<0->"🔴"
        value<100->"🟢"
        value<=220->"🟡"
        else->"🔴"
    }
    fun vpn(c:Context):Network?{
        val cm=c.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.firstOrNull{n->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true &&
            cm.getLinkProperties(n)?.linkAddresses?.any{it.address.hostAddress=="10.30.0.2"}==true
        }
    }
    fun country(c:Context):String{
        val network=vpn(c) ?: error("VPN")
        val conn=network.openConnection(java.net.URL("https://api.country.is/"),java.net.Proxy.NO_PROXY) as javax.net.ssl.HttpsURLConnection
        try{
            conn.instanceFollowRedirects=false;conn.useCaches=false
            conn.connectTimeout=6000;conn.readTimeout=6000
            val obj=conn.inputStream.bufferedReader().use{JSONObject(it.readLine().take(4096))}
            val ip=obj.getString("ip")
            require(android.util.Patterns.IP_ADDRESS.matcher(ip).matches())
            val code=obj.getString("country")
            require(code in Locale.getISOCountries())
            return flag(code)+"  "+Locale("",code).getDisplayCountry(Locale("ru"))+"   ·   "+ip
        }finally{conn.disconnect()}
    }
    fun refresh(old:JSONObject):JSONObject {
        val updated=Imports.fetch(old.getString("url"))
        val previous=old.getJSONArray("nodes").items().associateBy{it.optString("id")}
        for(item in updated.getJSONArray("nodes").items()){
            val prior=previous[item.optString("id")] ?: continue
            for(k in listOf("ms","secureDns"))if(prior.has(k))item.put(k,prior.get(k))
        }
        return updated
    }
    fun schedule(c:Context,enable:Boolean){
        val scheduler=c.getSystemService(JobScheduler::class.java)
        if(!enable){scheduler.cancel(4471);return}
        val job=JobInfo.Builder(4471,ComponentName(c,SyncFeeds::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true).setPeriodic(TimeUnit.HOURS.toMillis(24),TimeUnit.HOURS.toMillis(3)).build()
        check(scheduler.schedule(job)==JobScheduler.RESULT_SUCCESS)
    }
    @JvmStatic fun player(a:Activity){
        val dot=TextView(a).apply{
            setPadding(14,5,14,5);textSize=12f;setBackgroundColor(0x9a101010.toInt())
            isFocusable=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        a.addContentView(dot,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply{
            topMargin=(a.resources.displayMetrics.density*12).toInt();rightMargin=topMargin
        })
        dot.post(object:Runnable{
            override fun run(){
                if(a.isDestroyed || !dot.isAttachedToWindow)return
                val enabled=a.getSharedPreferences("auto",0).getBoolean("playerVpn",true)
                val status=Tunnel.status()
                dot.visibility=if(enabled && !a.isInPictureInPictureMode && a.hasWindowFocus())View.VISIBLE else View.GONE
                dot.text=when{status.startsWith("Подключён")->"● VPN";status=="Отключён"->"○ VPN";else->"◌ VPN"}
                dot.setTextColor(if(status.startsWith("Подключён"))0xff40db98.toInt() else Color.LTGRAY)
                dot.postDelayed(this,2500)
            }
        })
    }
}
class SyncFeeds:JobService(){
    private var job:Future<*>?=null
    override fun onStartJob(params:JobParameters):Boolean{
        val prefs=getSharedPreferences("auto",0)
        if(!prefs.getBoolean("daily",false))return false
        job=TvPanel.serial.submit{
            try{
                val db=Vault.load(this)
                val feeds=db.getJSONArray("feeds")
                var changed=0
                for(i in 0 until feeds.length()){
                    if(Thread.currentThread().isInterrupted)return@submit
                    runCatching{TvExtras.refresh(feeds.getJSONObject(i))}.onSuccess{feeds.put(i,it);changed++}
                }
                if(changed>0 && !Thread.currentThread().isInterrupted && prefs.getBoolean("daily",false)){
                    if(db.chosen()==null)db.put("selected",db.nodes().first().getString("id"))
                    Vault.save(this,db)
                    prefs.edit().putLong("synced",System.currentTimeMillis()).apply()
                }
            }catch(_:Exception){}finally{
                if(!Thread.currentThread().isInterrupted)jobFinished(params,false)
            }
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean{job?.cancel(true);return true}
}
