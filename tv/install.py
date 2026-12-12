from pathlib import Path
import re, shutil
app=Path('video/smarttubetv')
main=app/'src/main'
src=Path('vpn/V2rayNG/app/src/main')
ang='java/com/v2ray/ang'
def edit(p,fn):
    p.write_text(fn(p.read_text()))
def put(p,s):
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(s)
for n in """AppConfig dto/V2rayNShareItem enums/BalancerStrategyType fmt/V2rayNFmt core/CoreOutboundBuilder core/CoreNativeManager dto/V2rayConfig dto/VmessQRCode dto/entities/ProfileItem enums/EConfigType enums/NetworkType extension/StringExt extension/_Ext fmt/FmtBase fmt/Hysteria2Fmt fmt/ShadowsocksFmt fmt/SocksFmt fmt/TrojanFmt fmt/VlessFmt fmt/VmessFmt fmt/WireguardFmt util/JsonUtil util/Utils""".split():
    f=ang+'/'+n+'.kt'
    s=(src/f).read_text().replace('import com.v2ray.ang.BuildConfig','').replace('BuildConfig.APPLICATION_ID','"com.fa1l0r.youtube"').replace('"com.fa1l0r.youtube".startsWith("com.v2ray.ang")','true')
    s=re.sub(r'\bentries\.(firstOrNull|forEach|any|find)\b',r'values().\1',s)
    if n=='extension/_Ext': s=s.split('suspend fun delay')[0]
    put(main/f,s)
put(main/ang/'util/TvUtil.kt','''package com.v2ray.ang.util
object LogUtil {
    fun d(tag:String,msg:String) {}
    fun e(tag:String,msg:String,t:Throwable?=null) {}
    fun w(tag:String,msg:String,t:Throwable?=null) {}
    fun i(tag:String,msg:String) {}
}
object HttpUtil {
    fun toIdnDomain(host:String)=if(host.contains(":")) host else java.net.IDN.toASCII(host)
    fun resolveHostToIP(host:String,ipv6:Boolean)=java.net.InetAddress.getAllByName(host).map{it.hostAddress!!}.sortedBy{it.contains(":")!=ipv6}
}
''')
put(main/ang/'handler/MmkvManager.kt','''package com.v2ray.ang.handler
// Use upstream defaults without storing credentials in MMKV.
object MmkvManager {
    fun decodeSettingsBool(key:String,default:Boolean=false)=default
    fun decodeSettingsString(key:String,default:String?=null)=default
}
''')
for path in Path('tv').glob('*.kt'):
    shutil.copy(path,main/ang/path.name)
for folder in ['video','vpn','vpn/AndroidLibXrayLite','video/SharedModules','video/MediaServiceCore']:
    for f in Path(folder).glob('LICENSE*'):
        if f.is_file(): put(main/'assets/notices'/Path(folder).name/f.name,f.read_text())
put(main/'assets/tun.json',(src/'assets/v2ray_config_with_tun.json').read_text())
(app/'google-services.json').unlink(missing_ok=True)
edit(app/'build.gradle',lambda s:s.replace("apply plugin: 'com.android.application'","apply plugin: 'com.android.application'\napply plugin: 'kotlin-android'").replace('org.smarttube.stable','com.fa1l0r.youtube').replace('minSdkVersion project.properties.minSdkVersion','minSdkVersion 31').replace('versionName "32.80"','versionName "1.9"').replace('versionCode 2470','versionCode 2480').replace('targetSdkVersion project.properties.compileSdkVersion','targetSdkVersion 31').replace("enable true","enable false").replace("abiFilters 'armeabi-v7a', 'arm64-v8a'","abiFilters 'armeabi-v7a'").replace('abortOnError true','checkReleaseBuilds false')+"""
android.kotlinOptions.jvmTarget = "1.8"
dependencies {
    implementation 'com.google.zxing:core:3.5.3'
    implementation files('libs/libv2ray.aar')
    implementation 'com.google.code.gson:gson:2.11.0'
    implementation 'androidx.core:core-ktx:1.9.0'
}
""")

brand="Fa1l0r’s YouTube"
def patch(root,name,old,new):
    p=next(root.rglob(name+'.java'))
    assert old in p.read_text(),name
    edit(p,lambda s:s.replace(old,new,1))
manifest=main/'AndroidManifest.xml'
edit(manifest,lambda s:s.replace('android:allowBackup="true"','android:allowBackup="false"').replace('@mipmap/app_icon"','@drawable/fa_icon"').replace('@mipmap/app_banner','@drawable/fa_banner').replace('@mipmap/app_logo','@drawable/fa_icon').replace('<application','''<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
    <uses-permission android:name="android.permission.CHANGE_NETWORK_STATE"/>
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
    <application''',1).replace('</application>','''
        <activity android:name="com.fa1l0r.youtube.TvPanel" android:exported="false"
            android:theme="@android:style/Theme.Material.NoActionBar"/>
        <service android:name="com.fa1l0r.youtube.TvService" android:process=":vpn"
            android:permission="android.permission.BIND_VPN_SERVICE" android:exported="true"
            android:stopWithTask="false">
            <intent-filter><action android:name="android.net.VpnService"/></intent-filter>
        </service>
        <receiver android:name="com.fa1l0r.youtube.Boot" android:exported="false">
            <intent-filter><action android:name="android.intent.action.BOOT_COMPLETED"/></intent-filter>
        </receiver>
    </application>'''))
for p in (app/'src').rglob('strings.xml'):
    edit(p,lambda s:re.sub(r'(<string [^>]*name="(?:app_name|browse_title)"[^>]*>).*?(</string>)',r'\g<1>'+brand+r'\2',s))
patch(main,'MainApplication','super.onCreate();','''super.onCreate();
        if (android.app.Application.getProcessName().endsWith(":vpn")) return;
        com.liskovsoft.sharedutils.okhttp.TvAdFilter.setEnabled(getSharedPreferences("auto",0).getBoolean("adFilter",true));
        com.fa1l0r.youtube.Tunnel.watch(this);''')
patch(main,'SplashActivity','super.onCreate(savedInstanceState);','''super.onCreate(savedInstanceState);
        com.fa1l0r.youtube.Tunnel.auto(this,"launch");''')
patch(Path("video/common/src"),'BrowsePresenter','initPinnedSections();','''initPinnedSections();
        BrowseSection vpn = new BrowseSection(712031, "VPN", BrowseSection.TYPE_SETTINGS_GRID, R.drawable.icon_settings);
        vpn.setEnabled(true);
        mSections.add(0, vpn);
        mSettingsGridMapping.put(712031, () -> Collections.singletonList(new SettingsItem("Управление VPN", () -> {
            android.content.Context ctx = getContext();
            ctx.startActivity(new android.content.Intent().setClassName(ctx, "com.fa1l0r.youtube.TvPanel")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        }, R.drawable.icon_settings)));''')
patch(main,'BrowseFragment','super.onResume();','''super.onResume();
        // Dashboard manages VPN status.''')
patch(main,'BrowseFragment','long headerId = row.getHeaderItem().getId();','''long headerId = row.getHeaderItem().getId();
                    if(headerId==712031L){
                        startActivity(new android.content.Intent(getActivity(),com.fa1l0r.youtube.TvPanel.class));
                        return;
                    }''')
from PIL import Image,ImageDraw,ImageFont
d=main/'res/drawable-nodpi'
d.mkdir(exist_ok=True)
for banner in [False,True]:
    w,h=(1280,720) if banner else (720,720)
    im=Image.new("RGB",(w,h),"#0b1020")
    draw=ImageDraw.Draw(im)
    for y in range(h):
        draw.line((0,y,w,y),fill=(13+y//60,13+y//60,13+y//60))
    x=w//2
    y=254 if banner else 360
    size=165 if banner else 268
    def shape(color,points):
        draw.polygon([(x+a*size/100,y+b*size/100) for a,b in points],fill=color)
    shape('#ff0033',[(-82,-84),(87,-84),(57,-43),(-40,-43),(-40,11),(-82,81)])
    shape('#ffffff',[(-16,-23),(75,26),(-16,82)])
    if banner:
        font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',94)
        draw.text((x,535),brand,font=font,fill='white',anchor='mm')
    im.resize((w//2,h//2),Image.Resampling.LANCZOS).save(d/('fa_banner.png' if banner else 'fa_icon.png'))

prefs=next(Path("video/SharedModules/sharedutils/src").rglob("GlobalPreferences.java"))
shutil.copy("tv/AccountCipher.java",prefs.parent)
for key in ["MEDIA_SERVICE_ACCOUNT_DATA","OAUTH2_ACCOUNT_DATA","MEDIA_SERVICE_DATA"]:
    edit(prefs,lambda s:s.replace(f"return getData({key});",f"return AccountCipher.open({key}, getData({key}));").replace(f"setData({key}, data);",f"setData({key}, AccountCipher.seal({key}, data));"))

for p in (app/'src/ststable/res').rglob("app_*.png"):
    if p.stem.startswith(("app_icon","app_logo","app_banner")):
        shutil.copy(d/("fa_banner.png" if p.stem=="app_banner" else "fa_icon.png"),p)

shutil.copy("tv/SubscriptionText.java",main/ang)
# Compact TV navigation. Let Leanback continue to own focus and selection.
patch(main,'BrowseFragment','setBrandColor(ContextCompat.getColor(getContext(), brandColorRes));','setBrandColor(0xff0f0f0f);')
patch(main,'BrowseFragment','setSearchAffordanceColor(ContextCompat.getColor(getContext(), brandAccentColorRes));','setSearchAffordanceColor(0xff303030);')
patch(main,'IconHeaderItemPresenter','view.setAlpha(mUnselectedAlpha);','''mUnselectedAlpha = 0.88f;
        view.setAlpha(mUnselectedAlpha);
        float density = view.getResources().getDisplayMetrics().density;
        int inset = (int)(12*density);
        view.setPaddingRelative(inset,0,inset,0);
        view.setMinimumHeight((int)(40*density));
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        int[][] states = {{android.R.attr.state_focused},{android.R.attr.state_selected},{}};
        int[] fills = {0xfff5f5f5,0xff303030,0x00000000};
        for(int i=0;i<states.length;i++){
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setCornerRadius(24*density);
            pill.setColor(fills[i]);
            bg.addState(states[i],pill);
        }
        view.setBackground(bg);
        android.content.res.ColorStateList ink = new android.content.res.ColorStateList(states,
            new int[]{0xff111111,0xffffffff,0xffeeeeee});
        TextView title = view.findViewById(R.id.header_label);
        title.setDuplicateParentStateEnabled(true);
        title.setTextColor(ink);
        title.setTextSize(16);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
        ImageView mark = view.findViewById(R.id.header_icon);
        mark.setDuplicateParentStateEnabled(true);
        if(mIconUrl==null) mark.setImageTintList(ink);
        ''')
edit(main/'res/layout/icon_header_item.xml',lambda s:s.replace('android:orientation="horizontal"','android:gravity="center_vertical" android:orientation="horizontal"').replace('32dp','24dp').replace('3dp','0dp'))
patch(main,'VideoCardPresenter','int backgroundColor = selected ? mSelectedBackgroundColor : mDefaultBackgroundColor;','''int backgroundColor = selected ? 0xff252525 : 0xff0f0f0f;
        float density = view.getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable outline = new android.graphics.drawable.GradientDrawable();
        outline.setColor(backgroundColor);
        outline.setCornerRadius(12*density);
        view.setBackground(outline);
        view.setClipToOutline(true);
        android.graphics.drawable.GradientDrawable frame = new android.graphics.drawable.GradientDrawable();
        frame.setCornerRadius(12*density);
        frame.setStroke((int)(3*density),selected ? 0xffffffff : 0);
        view.setForeground(frame);''')
patch(main,'VideoCardPresenter','int textColor = selected ? mSelectedTextColor : mDefaultTextColor;', 'int textColor = 0xfff5f5f5;')
patch(main,'VideoCardPresenter','titleText.setTextColor(textColor);','''titleText.setTextColor(textColor);
            titleText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));''')
patch(main,'VideoCardPresenter','contentText.setTextColor(textColor);','contentText.setTextColor(0xffaaaaaa);')

shutil.copy("tv/TunnelHealth.java",main/ang)
shutil.copy("tv/tv-dns.json",main/"assets")
patch(Path("video/common/src"),"BrowsePresenter","return getSidebarService().getSectionIndex(o1.getId()) - getSidebarService().getSectionIndex(o2.getId());","""if (o1.getId()==712031 || o2.getId()==712031) return Boolean.compare(o2.getId()==712031,o1.getId()==712031);
            return getSidebarService().getSectionIndex(o1.getId()) - getSidebarService().getSectionIndex(o2.getId());""")

icons={
"menu":"M3,5H21 M3,12H21 M3,19H21",
"official":"M5,5 H19 Q22,5 22,8 V16 Q22,19 19,19 H5 Q2,19 2,16 V8 Q2,5 5,5 Z M10,9 L15,12 L10,15 Z",
"musicapp":"M2,12 A10,10 0,1 0,22 12 A10,10 0,1 0,2 12 M14,7 V14 A3,2.5 0,1 1,11 11.5 H14 M14,7 L17,8",
"block":"M3,12 A9,9 0,1 0,21 12 A9,9 0,1 0,3 12 M6,6 L18,18",
"shield":"M12,2 L21,6 V12 Q20,19 12,22 Q4,19 3,12 V6 Z M8,12 L11,15 L16,9",
"mic":"M9,5 A3,3 0,0 1,15 5 V11 A3,3 0,0 1,9 11 Z M5,10 V11 A7,7 0,0 0,19 11 V10 M12,18 V22",
"account":"M12,2 A10,10 0,1 0,12.01 2 Z M12,6 A3,3 0,1 0,12.01 6 Z M5,19 Q12,10 19,19",
"home":"M3,11 L12,3 L21,11 V21 H15 V14 H9 V21 H3 Z",
"short":"M6,8 Q4,5 8,4 L16,2 Q23,4 17,9 L15,10 Q22,12 19,17 L9,22 Q2,21 6,16 L9,14 Q2,13 6,8 Z M11,10 L14,12 L11,14 Z",
"subs":"M3,8 H21 V21 H3 Z M6,5 H18 M9,2 H15 M10,12 L15,15 L10,18 Z",
"history":"M3,11 A9,9 0,1 1,5 18 M2,6 L3,11 L8,10 M12,7 V12 L16,15",
"library":"M2,6 V22 H18 M6,2 H22 V18 H6 Z M12,7 L17,10 L12,13 Z",
"settings":"M12,8 A4,4 0,1 0,12.01 8 Z M9,2 H15 L16,5 L19,5 L22,10 L20,12 L22,15 L19,19 L16,19 L15,22 H9 L8,19 H5 L2,15 L4,12 L2,10 L5,5 H8 Z",
"bell":"M4,17 Q6,15 6,10 Q6,3 12,3 Q18,3 18,10 Q18,15 20,17 Z M10,21 H14",
"reload":"M20,9 A9,9 0,1 0,20 16 M20,4 V9 H15",
"search":"M10,3 A7,7 0,1 0,10.01 3 Z M15,15 L22,22"
}
vector='<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'
for name,path in icons.items():
    put(main/f'res/drawable/room_{name}.xml',vector+f'<path android:pathData="{path}" android:strokeColor="#ffffff" android:strokeWidth="1.7" android:strokeLineCap="round" android:strokeLineJoin="round"/></vector>')
put(main/'res/drawable/room_play.xml',vector.replace('android:width="24dp"','android:width="32dp"')+'<path android:fillColor="#ff0033" android:pathData="M5,3 H19 Q24,3 24,8 V16 Q24,21 19,21 H5 Q0,21 0,16 V8 Q0,3 5,3 Z"/><path android:fillColor="#ffffff" android:pathData="M10,8 L16,12 L10,16 Z"/></vector>')

patch(main,"BrowseActivity","setContentView(R.layout.fragment_main);","""room = new com.fa1l0r.youtube.HomeScreen(this);
            setContentView(R.layout.fragment_main);
            room.mount();""")
patch(main,"BrowseActivity","private static final String TAG", """com.fa1l0r.youtube.HomeScreen room;
    @Override protected void onResume(){
        super.onResume();
        if(room!=null)room.resumeScreen();
    }
    @Override protected void onPause(){
        if(room!=null)room.pauseScreen();
        super.onPause();
    }
    @Override public void onBackPressed(){
        if(room==null || !room.back())super.onBackPressed();
    }
    @Override public void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==7182 && result==RESULT_OK && room!=null)room.allowed();
    }
    private static final String TAG""")
patch(main,"BrowseFragment","public void updateSection(VideoGroup group) {","""public void updateSection(VideoGroup group) {
        if(getActivity() instanceof BrowseActivity){
            com.fa1l0r.youtube.HomeScreen room=((BrowseActivity)getActivity()).room;
            if(room!=null)room.accept(group);
        }""")
patch(main,"BrowseFragment","public void updateSection(SettingsGroup group) {","""public void updateSection(SettingsGroup group) {
        if(getActivity() instanceof BrowseActivity){
            com.fa1l0r.youtube.HomeScreen room=((BrowseActivity)getActivity()).room;
            if(room!=null)room.syncScreen();
        }""")
patch(main,"BrowseFragment","mBrowsePresenter.onViewInitialized();","""mBrowsePresenter.onViewInitialized();
        if(getActivity() instanceof BrowseActivity && ((BrowseActivity)getActivity()).room!=null)
            ((BrowseActivity)getActivity()).room.syncScreen();""")

patch(Path("video/common/src"),"BrowsePresenter","public boolean isHomeSection() {","""public com.liskovsoft.mediaserviceinterfaces.SignInService tvSignIn(){
        return getSignInService();
    }
    public boolean isHomeSection() {""")
patch(main,"PlaybackActivity","setContentView(R.layout.fragment_playback);","""setContentView(R.layout.fragment_playback);
        com.fa1l0r.youtube.TvExtras.player(this);""")
edit(manifest,lambda s:s.replace('<application','''<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>
    <application''',1).replace('</application>','''
        <activity android:name="com.fa1l0r.youtube.Updates" android:exported="false"
            android:theme="@android:style/Theme.Material.NoActionBar"/>
        <provider android:name="com.fa1l0r.youtube.ReleaseProvider" android:exported="false"
            android:grantUriPermissions="true" android:authorities="${applicationId}.release">
            <meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/tv_packages"/>
        </provider>
        <service android:name="com.fa1l0r.youtube.SyncFeeds" android:exported="true"
            android:permission="android.permission.BIND_JOB_SERVICE"/>
    </application>'''))
put(main/'res/xml/tv_packages.xml','<paths><cache-path name="release" path="tv-install/"/></paths>')

# Reject incomplete device authorization instead of reporting an empty success.
manager=Path('video/MediaServiceCore/youtubeapi/src')
patch(manager,'YouTubeAccountManager','persistRefreshToken(token.getRefreshToken());','''if (emitter.isDisposed()) return;
                if (token == null || token.getRefreshToken() == null || token.getRefreshToken().isEmpty()) {
                    RxHelper.onError(emitter, "Missing authorization");
                    return;
                }
                persistRefreshToken(token.getRefreshToken());''')
patch(manager,'YouTubeAccountManager','YouTubeAccount tempAccount = YouTubeAccount.fromToken(refreshToken);','''Account previous = getSelectedAccount();
        YouTubeAccount tempAccount = YouTubeAccount.fromToken(refreshToken);''')
patch(manager,'YouTubeAccountManager','addAccount(tempAccount);','''addAccount(tempAccount);
        try {''')
patch(manager,'YouTubeAccountManager','if (accountsInt != null) {','''if (accountsInt == null || accountsInt.isEmpty()) throw new IllegalStateException("No YouTube profiles");
        } catch (RuntimeException failure) {
            mAccounts.remove(tempAccount);
            selectAccount(previous);
            mSignInService.invalidateCache();
            throw failure;
        }
        if (accountsInt != null) {''')
patch(manager,'YouTubeAccountManager','addAccount(tempAccount);','''List<AccountInt> accountsInt;
        addAccount(tempAccount);''')
patch(manager,'YouTubeAccountManager','List<AccountInt> accountsInt = getAuthService().getAccounts();','accountsInt = getAuthService().getAccounts();')

put(main/'assets/notices/ZXing-LICENSE.txt',Path("ZXing-LICENSE.txt").read_text())

# SmartTube's Retrofit API client inherits the shared OkHttp client. Stop
# ad calls locally before the network, without changing media or login URLs.
shared=Path("video/SharedModules/sharedutils/src")
shutil.copy("tv/TvAdFilter.java",next(shared.rglob("OkHttpManager.java")).parent)
patch(shared,"OkHttpManager","OkHttpCommons.setupBuilder(new OkHttpClient.Builder()).build();",'''OkHttpCommons.setupBuilder(new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request req = chain.request();
                    if (!TvAdFilter.blocks(req.url().host(), req.url().encodedPath())) {
                        return chain.proceed(req);
                    }
                    return new Response.Builder().request(req).protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(204).message("No Content")
                            .body(okhttp3.ResponseBody.create(null, new byte[0])).build();
                })).build();''')

# Only query the TV clients and the Play Store on Android 11+.
edit(manifest,lambda s:s.replace('<application','''<queries>
        <package android:name="com.google.android.youtube.tv"/>
        <package android:name="com.google.android.youtube.tvmusic"/>
        <package android:name="com.android.vending"/>
    </queries>
    <application''',1))
