package com.fa1l0r.youtube

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import java.security.MessageDigest
import android.view.*
import android.widget.*
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.net.URL
import java.io.*
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

class ReleaseProvider:FileProvider()

class Updates:Activity(){
    private lateinit var note:TextView
    private var running=false
    private var permissionPending=false
    private val dir get()=cacheDir.resolve("tv-install")
    private val apk get()=dir.resolve("update.apk")
    private val path="https://github.com/fa1l0r/Fa1l0rs-YouTube/releases"
    private val appInfo get()=packageManager.getPackageInfo(packageName,PackageManager.GET_SIGNING_CERTIFICATES)
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val root=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff101010.toInt())
            val p=(resources.displayMetrics.density*38).toInt()
            setPadding(p,p,p,p)
        }
        fun label(s:String,size:Float)=TextView(this).apply{text=s;textSize=size;setTextColor(-1);setPadding(8,10,8,16)}
        root.addView(label("Fa1l0r’s YouTube   /   Обновления    "+appInfo.versionName,23f))
        note=label("Обновления без входа в GitHub. После проверки подписи подтвердите установку в Android.",16f)
        root.addView(note)
        fun row(s:String,run:()->Unit){
            root.addView(Button(this).apply{text=s;isAllCaps=false;isFocusable=true;setOnClickListener{if(!running)run()}})
        }
        row("Обновить приложение"){checkRemote()}
        row("Открыть файл APK или ZIP"){
            for(action in listOf(Intent.ACTION_OPEN_DOCUMENT,Intent.ACTION_GET_CONTENT)){
                try{
                    startActivityForResult(Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),18)
                    return@row
                }catch(_:ActivityNotFoundException){}
            }
            note.text="Нет приложения для выбора файлов"
        }
        row("Назад"){finish()}
        setContentView(ScrollView(this).apply{addView(root)})
        // Retire the obsolete encrypted credential without touching VPN profiles.
        TvPanel.serial.execute{runCatching{
            val db=Vault.load(this)
            if(db.has("gh")){db.remove("gh");Vault.save(this,db)}
        }}
        if(state==null && intent.getBooleanExtra("check",false))checkRemote()
        permissionPending=state?.getBoolean("permission")==true
    }
    private fun ui(fn:()->Unit){runOnUiThread{if(!isDestroyed && !isFinishing)fn()}}
    private fun work(fn:()->Unit){
        running=true
        note.text="Проверяем…"
        TvPanel.serial.execute{
            try{fn()}catch(e:Exception){
                apk.delete()
                ui{note.text=when(e){
                    is SecurityException->"Пакет, версия или подпись не совпадают. Установка отменена."
                    else->"Не удалось получить обновление. Проверьте файл и подключение к интернету."
                }}
            }finally{ui{running=false}}
        }
    }
    override fun onSaveInstanceState(outState:Bundle){
        outState.putBoolean("permission",permissionPending)
        super.onSaveInstanceState(outState)
    }
    private fun <T> read(address:String,action:(InputStream)->T):T{
        var url=URL(address)
        repeat(5){
            require(url.protocol=="https" && url.userInfo==null)
            val conn=url.openConnection() as HttpsURLConnection
            try{
                conn.instanceFollowRedirects=false
                conn.connectTimeout=10000;conn.readTimeout=25000;conn.useCaches=false
                conn.setRequestProperty("User-Agent","Fa1l0rs-YouTube-TV")
                when(conn.responseCode){
                    200->return conn.inputStream.use(action)
                    301,302,307,308->url=URL(url,conn.getHeaderField("Location"))
                    else->error("download")
                }
            }finally{conn.disconnect()}
        }
        error("redirect")
    }
    private fun checkRemote()=work{
        val meta=read(path+"/latest/download/update.json"){input->
            val bytes=ByteArrayOutputStream()
            val block=ByteArray(1024)
            while(true){
                val n=input.read(block)
                if(n<0)break
                require(bytes.size()+n<=8192)
                bytes.write(block,0,n)
            }
            JSONObject(bytes.toString("UTF-8"))
        }
        val version=meta.getString("version")
        val build=meta.getLong("code")
        val size=meta.getLong("size")
        val digest=meta.getString("sha256")
        require(version.matches(Regex("[0-9]+([.][0-9]+){1,2}")) && build>0)
        require(size in 1L..(160L*1024*1024) && digest.matches(Regex("[0-9a-f]{64}")))
        if(build<=appInfo.longVersionCode){
            ui{note.text="Обновлений нет. Установлена версия "+appInfo.versionName}
            return@work
        }
        ui{note.text="Скачиваем версию "+version+"…"}
        read(path+"/download/v"+version+"/Fa1l0rs-YouTube-v"+version+"-armeabi-v7a.apk"){input->
            val hash=MessageDigest.getInstance("SHA-256")
            var count=0L
            var shown=-1
            check(dir.isDirectory || dir.mkdirs())
            apk.outputStream().buffered().use{out->
                val chunk=ByteArray(65536)
                while(true){
                    if(isFinishing || isDestroyed)throw InterruptedIOException()
                    val n=input.read(chunk)
                    if(n<0)break
                    count+=n
                    require(count<=size)
                    hash.update(chunk,0,n)
                    out.write(chunk,0,n)
                    val percent=(100*count/size).toInt()
                    if(percent!=shown){
                        shown=percent
                        ui{note.text="Версия "+version+"   •   Загружено "+percent+"%"}
                    }
                }
            }
            if(count!=size || hash.digest().joinToString(""){"%02x".format(it.toInt() and 255)}!=digest)
                throw SecurityException()
        }
        verify(build,version)
        ui{note.text="Подпись проверена. Подтвердите установку в Android.";install()}
    }
    private fun stage(input:InputStream){
        dir.mkdirs()
        val src=BufferedInputStream(input,65536)
        src.mark(1024)
        val header=ByteArray(512)
        var count=0
        while(count<header.size){val n=src.read(header,count,header.size-count);if(n<=0)break;count+=n}
        src.reset()
        fun copy(stream:InputStream){
            apk.outputStream().use{out->
                var total=0L;val b=ByteArray(65536)
                while(true){
                    val n=stream.read(b)
                    if(n<0)break
                    total+=n;require(total<=160L*1024*1024)
                    out.write(b,0,n)
                }
            }
        }
        val archive=String(header,0,maxOf(count,0),Charsets.ISO_8859_1)
        if(archive.contains("Fa1l0rs-YouTube") || archive.contains("SHA256SUMS") || archive.contains("verified.txt") || archive.contains("badging.txt")){
            ZipInputStream(src).use{zip->
                var found=false
                var skipped=0
                val scratch=ByteArray(8192)
                for(i in 0..10){
                    val entry=zip.nextEntry ?: break
                    if(entry.name.endsWith(".apk",true)){copy(zip);found=true;break}
                    while(true){val n=zip.read(scratch);if(n<0)break;skipped+=n;require(skipped<4194304)}
                }
                check(found)
            }
        }else copy(src)
        verify()
        ui{note.text="Подпись проверена. Подтвердите установку в Android.";install()}
    }
    private fun verify(build:Long?=null,version:String?=null){
        val candidate=packageManager.getPackageArchiveInfo(apk.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw SecurityException()
        val own=appInfo
        if((build!=null && (candidate.longVersionCode!=build || candidate.versionName!=version)) || candidate.packageName!=packageName || candidate.longVersionCode<=own.longVersionCode ||
            candidate.signingInfo?.apkContentsSigners?.singleOrNull()!=own.signingInfo!!.apkContentsSigners.single())throw SecurityException()
    }
    private fun install(){
        try{
            if(!packageManager.canRequestPackageInstalls()){
                permissionPending=true
                startActivityForResult(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+packageName)),19)
                return
            }
            val uri=FileProvider.getUriForFile(this,packageName+".release",apk)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }catch(e:Exception){note.text="Установщик недоступен. Проверьте разрешение на установку приложений."}
    }
    override fun onActivityResult(code:Int,result:Int,i:Intent?){
        super.onActivityResult(code,result,i)
        if(code==19 && permissionPending){
            permissionPending=false
            if(packageManager.canRequestPackageInstalls())work{verify();ui{install()}} else note.text="Установка не разрешена"
        }
        if(code==18 && result==RESULT_OK){
            val uri=i?.data ?: return
            if(uri.scheme=="content")work{contentResolver.openInputStream(uri)!!.use{stage(it)}}
        }
    }
}
