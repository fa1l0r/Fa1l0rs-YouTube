package com.fa1l0r.youtube

import android.content.Context
import android.security.keystore.*
import android.util.AtomicFile
import android.util.Base64
import com.google.gson.Gson
import com.v2ray.ang.core.CoreOutboundBuilder
import com.v2ray.ang.fmt.*
import java.net.URL
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection
import org.json.*

object Vault {
    private const val alias="tv-profiles-v1"
    private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }
    private fun file(c:Context)=AtomicFile(c.noBackupFilesDir.resolve("servers"))
    fun load(c:Context):JSONObject {
        val f=file(c)
        if(!f.baseFile.exists()) return JSONObject().put("feeds",JSONArray())
        val b=f.readFully()
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,b,0,12))
        return JSONObject(String(cipher.doFinal(b,12,b.size-12),Charsets.UTF_8))
    }
    fun save(c:Context,data:JSONObject) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val bytes=cipher.iv+cipher.doFinal(data.toString().toByteArray())
        val f=file(c)
        val out=f.startWrite()
        try { out.write(bytes);f.finishWrite(out) }
        catch(e:Exception){f.failWrite(out);throw e}
    }
}
fun JSONArray.items()=(0 until length()).map { getJSONObject(it) }
fun JSONObject.nodes()=getJSONArray("feeds").items().flatMap { it.getJSONArray("nodes").items() }
fun JSONObject.chosen()=nodes().firstOrNull{it.getString("id")==optString("selected")}

object Imports {
    private val gson=Gson()
    private fun fromLink(line:String):JSONObject {
        val profile=when(line.substringBefore(":").lowercase()){
            "v2rayn"->V2rayNFmt.parse(listOf(line),"tv").firstOrNull()
            "vless"->VlessFmt.parse(line)
            "vmess"->VmessFmt.parse(line)
            "trojan"->TrojanFmt.parse(line)
            "ss"->ShadowsocksFmt.parse(line)
            "socks","socks4","socks5"->SocksFmt.parse(line)
            "wireguard","wg"->WireguardFmt.parse(line)
            "hy2","hysteria2"->Hysteria2Fmt.parse(line)
            else->null
        } ?: error("format")
        val ob=CoreOutboundBuilder.convert(profile) ?: error("outbound")
        return JSONObject().put("remarks",profile.remarks).put("outbounds",JSONArray()
            .put(JSONObject(gson.toJson(ob)).put("tag","proxy")))
    }
    fun parse(text:String,url:String):JSONArray {
        val data=text.trim().removePrefix("\uFEFF").trim()
        val body=if(data.startsWith("{")||data.startsWith("[")||data.contains("://"))data
            else String(Base64.decode(data.replace('-','+').replace('_','/'),Base64.DEFAULT),Charsets.UTF_8).trim()
        val list=when {
            body.startsWith("[")->JSONArray(body).items()
            body.startsWith("{")->listOf(JSONObject(body))
            else->body.lineSequence().mapNotNull{runCatching{fromLink(it.trim())}.getOrNull()}.take(1000).toList()
        }
        val nodes=JSONArray()
        for(raw in list.take(1000)){
            val obs=raw.optJSONArray("outbounds") ?: continue
            if(obs.length()==0)continue
            val name=raw.optString("remarks").ifBlank{"Сервер "+(nodes.length()+1)}.take(72)
            val id=java.util.UUID.nameUUIDFromBytes((url+"\n"+obs).toByteArray())
            nodes.put(JSONObject().put("name",name).put("id",id.toString()).put("config",raw))
        }
        require(nodes.length()>0)
        return nodes
    }
    fun fetch(url:String):JSONObject {
        val conn=URL(url).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects=false
            conn.connectTimeout=10000
            conn.readTimeout=15000
            conn.setRequestProperty("User-Agent","v2rayNG/2.3.15")
            require(conn.responseCode==200)
            val out=java.io.ByteArrayOutputStream()
            conn.inputStream.use { input->
                val buf=ByteArray(8192)
                while(true){
                    val n=input.read(buf)
                    if(n<0)break
                    require(out.size()+n<=4194304)
                    out.write(buf,0,n)
                }
            }
            return JSONObject().put("url",url).put("nodes",parse(out.toString("UTF-8"),url))
        } finally {conn.disconnect()}
    }
    fun config(c:Context,node:JSONObject,test:Boolean=false,secureDns:Boolean=true):String {
        val base=JSONObject(c.assets.open("tun.json").bufferedReader().use{it.readText()})
        val raw=node.getJSONObject("config")
        for(key in listOf("outbounds","routing","dns","observatory","burstObservatory","fakedns")){
            if(raw.has(key))base.put(key,raw.get(key))
        }
        if(!raw.has("dns"))base.remove("dns")
        base.getJSONObject("log").put("loglevel","none")
        val tun=base.getJSONArray("inbounds").getJSONObject(1)
        tun.getJSONObject("settings").put("MTU",1400)
        // Keep custom routing/DNS intact. Plain subscriptions often don't relay UDP/53.
        if(!test && secureDns && !raw.has("dns") && !raw.has("routing")){
            val recipe=JSONObject(c.assets.open("tv-dns.json").bufferedReader().use{it.readText()})
            base.put("dns",recipe.getJSONObject("dns"))
            base.put("routing",recipe.getJSONObject("routing"))
            base.getJSONArray("outbounds").put(recipe.getJSONObject("outbound"))
        }
        base.put("inbounds",if(test)JSONArray() else JSONArray().put(tun))
        return base.toString()
    }
}
