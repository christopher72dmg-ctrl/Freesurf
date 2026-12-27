package ca.grandlake.freesurf;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;

import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONArray;
import java.util.*;
import java.io.*;

public class MainActivity extends Activity {
    LinearLayout root, home;
    GridLayout grid;
    EditText address;
    Button filter, star;
    WebView web;
    SharedPreferences prefs;
    JSONArray sites;
    volatile boolean blocking = true;
    String engine;
    String searchScript;
    boolean resultsUrl(String url){
        if(url==null || !"FreeSurf".equals(engine))return false;
        Uri u=Uri.parse(url);
        return "https".equals(u.getScheme()) && "html.duckduckgo.com".equals(u.getHost())
            && "/html/".equals(u.getPath());
    }
    Set<String> hidden(){
        return new TreeSet<>(prefs.getStringSet("hidden",Collections.emptySet()));
    }
    void manageHidden(){
        String[] hosts=hidden().toArray(new String[0]);
        if(hosts.length==0){say("Use Hide under a FreeSurf result to exclude a site");return;}
        new AlertDialog.Builder(this).setTitle("Tap a site to restore it")
            .setItems(hosts,(d,i)->{
                Set<String> list=hidden();
                list.remove(hosts[i]);
                prefs.edit().putStringSet("hidden",list).apply();
                say("Restored "+hosts[i]);
            }).show();
    }
    void exclude(WebView view,String host){
        if(host==null || host.length()>253 || !host.matches("[a-z0-9.-]+"))return;
        new AlertDialog.Builder(this).setMessage("Hide "+host+" and its subdomains from FreeSurf searches?")
            .setNegativeButton("Cancel",null).setPositiveButton("Hide",(d,i)->{
                Set<String> list=hidden();
                list.add(host);
                prefs.edit().putStringSet("hidden",list).apply();
                if(view==web && resultsUrl(view.getUrl()))
                    view.evaluateJavascript("window.fsExclude && window.fsExclude("+org.json.JSONObject.quote(host)+")",null);
            }).show();
    }
    static final String[] ADS = {"doubleclick.net","googlesyndication.com","googleadservices.com",
        "googletagmanager.com","google-analytics.com","adnxs.com","taboola.com","outbrain.com",
        "criteo.com","criteo.net","amazon-adsystem.com","scorecardresearch.com","adsrvr.org",
        "pubmatic.com","rubiconproject.com","hotjar.com","connect.facebook.net","quantserve.com",
        "popads.net","popcash.net","propellerads.com","adsterra.com","adskeeper.com",
        "mgid.com","revcontent.com","sharethrough.com","smartadserver.com","openx.net",
        "casalemedia.com","moatads.com","adform.net","scorecardresearch.net","clarity.ms"};

    int blocked;
    void updateMeter(){
        String digits=blocked>999?"999+":String.format(Locale.ROOT,"%03d",blocked);
        filter.setText(blocking?"ON\n"+digits:"OFF");
        filter.setTextColor(blocking?0xffffbe58:0xffdddddd);
        filter.setContentDescription("Filter "+(blocking?"on":"off")+", "+blocked+" blocked this session");
    }
    void countBlock(WebView source){
        filter.post(()->{
            if(source==web){blocked++;updateMeter();}
        });
    }

    int dp(int n){ return Math.round(n*getResources().getDisplayMetrics().density); }
    LinearLayout row(LinearLayout parent){
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER);
        parent.addView(r,-1,-2);
        return r;
    }
    Button button(ViewGroup parent,String name,Runnable action){
        Button b = new Button(this);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(5),0,dp(5),0);
        b.setTextColor(0xff83f4dd);
        b.setOnClickListener(v->action.run());
        if(parent instanceof LinearLayout)
            parent.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
        else parent.addView(b);
        return b;
    }
    void say(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("local",MODE_PRIVATE);
        try{ sites=new JSONArray(prefs.getString("sites","[]")); }
        catch(Exception e){sites=new JSONArray();}
        engine=prefs.getString("searchMode","FreeSurf");
        try(BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open("search.js"),"UTF-8"))){
            StringBuilder script=new StringBuilder();
            String line;
            while((line=in.readLine())!=null)script.append(line).append('\n');
            searchScript=script.toString();
        }catch(IOException e){say("Search filter unavailable");}
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff101b24);
        root.setFocusableInTouchMode(true);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(6)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                dp(6)+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i.consumeSystemWindowInsets();
        });
        setContentView(root);
        LinearLayout top=row(root);
        address=new EditText(this);
        address.setHint("Search or enter website");
        address.setSingleLine();
        address.setSelectAllOnFocus(true);
        address.setInputType(17);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v,id,event)->{
            if(event==null || event.getAction()==KeyEvent.ACTION_DOWN) go();
            return true;
        });
        top.addView(address,new LinearLayout.LayoutParams(0,dp(50),5));
        button(top,"Go",this::go);
        LinearLayout bar=row(root);
        button(bar,"◀",()->{if(web!=null) onBackPressed();}).setContentDescription("Back");
        button(bar,"▶",()->{if(web!=null && web.canGoForward())web.goForward();}).setContentDescription("Forward");
        button(bar,"↻",()->{if(web!=null)web.reload();}).setContentDescription("Reload");
        button(bar,"Home",this::closePage);
        star=button(bar,"☆",this::save);
        star.setTextSize(24);
        star.setTextColor(0xffffbe58);
        star.setContentDescription("Save site");
        button(bar,"Clear",this::clearOverlays).setTextSize(12);
        filter=button(bar,"On",()->{
            blocking=!blocking;
            updateMeter();
            say(blocking?"Ad filter on":"Ad filter off until Home");
            if(web!=null)web.reload();
        });
        filter.setTextSize(12);
        filter.setTypeface(android.graphics.Typeface.MONOSPACE);
        filter.setOnLongClickListener(v->{say(blocked+" blocked requests, prompts and redirects since launch");return true;});
        updateMeter();
        home=new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        root.addView(home,-1,-1);
        TextView brand=new TextView(this);
        brand.setText("FreeSurf");
        brand.setTextColor(0xffffbe58);
        brand.setTextSize(29);
        brand.setGravity(Gravity.CENTER);
        home.addView(brand,-1,dp(58));
        LinearLayout options=row(home);
        Button search=button(options,engine,()->{});
        search.setTextSize(12);
        button(options,"Hidden",this::manageHidden).setTextSize(12);
        String[] choices={"FreeSurf","DuckDuckGo","Google","Bing"};
        search.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Search engine")
            .setItems(choices,(d,i)->{
                engine=choices[i]; search.setText(engine);
                prefs.edit().putString("searchMode",engine).apply();
            }).show());
        button(options,"Import",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
        button(options,"Export",()->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE,"FreeSurf.json"),2));
        ScrollView scroll=new ScrollView(this);
        home.addView(scroll,-1,-1);
        grid=new GridLayout(this);
        scroll.addView(grid);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol) tiles();
        });
        root.requestFocus();
    }

    boolean valid(String url){
        Uri u=Uri.parse(url);
        return ("https".equals(u.getScheme())||"http".equals(u.getScheme()))
            && u.getHost()!=null && !u.getHost().isEmpty() && u.getUserInfo()==null;
    }
    void go(){
        String s=address.getText().toString().trim();
        if(s.isEmpty())return;
        if(!s.contains("://")){
            if(s.contains(".")&&!s.contains(" "))s="https://"+s;
            else s=(engine.equals("FreeSurf")?"https://html.duckduckgo.com/html/?q=":
                engine.equals("Google")?"https://www.google.com/search?q=":
                engine.equals("Bing")?"https://www.bing.com/search?q=":"https://duckduckgo.com/?q=")+Uri.encode(s);
        }
        open(s);
    }
    void open(String url){
        if(!valid(url)){say("Check website address");return;}
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);
        home.setVisibility(View.GONE);
        if(web==null){
            web=new WebView(this);
            root.addView(web,-1,-1);
            WebSettings s=web.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setAllowFileAccess(false);
            s.setAllowContentAccess(false);
            s.setSupportMultipleWindows(true);
            s.setJavaScriptCanOpenWindowsAutomatically(false);
            s.setMediaPlaybackRequiresUserGesture(true);
            s.setBuiltInZoomControls(true);
            s.setDisplayZoomControls(false);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
            web.setWebChromeClient(new WebChromeClient(){
                @Override public boolean onJsAlert(WebView v,String url,String msg,JsResult result){
                    if(!blocking)return false;
                    countBlock(v); result.cancel(); return true;
                }
                @Override public boolean onJsConfirm(WebView v,String url,String msg,JsResult result){
                    if(!blocking)return false;
                    countBlock(v); result.cancel(); return true;
                }
                @Override public boolean onJsPrompt(WebView v,String url,String msg,String value,JsPromptResult result){
                    if(!blocking)return false;
                    countBlock(v); result.cancel(); return true;
                }
            });
            web.setWebViewClient(new WebViewClient(){
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                    String host=req.getUrl().getHost();
                    if(blocking && host!=null && !req.isForMainFrame()){
                        host=host.toLowerCase(Locale.ROOT);
                        for(String ad:ADS)if(host.equals(ad)||host.endsWith("."+ad)){
                            countBlock(v);
                            return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                        }
                    }
                    return null;
                }
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                    if(!req.isForMainFrame())return false;
                    if("freesurf".equals(req.getUrl().getScheme())){
                        if(req.hasGesture() && resultsUrl(v.getUrl()) && "hide".equals(req.getUrl().getHost()))
                            exclude(v,req.getUrl().getLastPathSegment());
                        return true;
                    }
                    if(!valid(req.getUrl().toString()))return true;
                    if(blocking&&!req.hasGesture()&&!req.isRedirect()&&v.getUrl()!=null
                        && !Objects.equals(Uri.parse(v.getUrl()).getHost(),req.getUrl().getHost())){
                        countBlock(v);
                        return true;
                    }
                    return false;
                }
                @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload){
                    if(v==web)showUrl(url);
                }
                @Override public void onPageFinished(WebView v,String url){
                    if(v!=web)return;
                    if(!address.hasFocus())showUrl(v.getUrl());
                    if(searchScript!=null && resultsUrl(url) && url.equals(v.getUrl())){
                        v.evaluateJavascript("if(location.origin==='https://html.duckduckgo.com' && location.pathname==='/html/') {"
                            +searchScript+"("+new JSONArray(hidden())+",false);}",null);
                    }
                }
            });
        }
        web.requestFocus();
        showUrl(url);
        web.loadUrl(url);
    }
    // Only run after a deliberate tap. Never click consent buttons or follow links.
    void clearOverlays(){
        if(web==null){say("Clear hides page pop-ups");return;}
        web.evaluateJavascript("(function(){var count=0;"
            +"document.querySelectorAll('body *').forEach(function(el){"
            +"var dialog=el.matches('dialog[open],[aria-modal=true],[role=dialog],[role=alertdialog]');"
            +"if(!dialog && getComputedStyle(el).position!=='fixed')return;"
            +"var verify='[src*=captcha i],[src*=challenges.cloudflare.com i],[class*=captcha i],[id*=captcha i],.cf-turnstile';"
            +"if(el.matches(verify)||el.closest(verify)||el.querySelector(verify))return;"
            +"if(/verify (you|that you)|are you human|not a robot|security check/i.test(el.innerText||''))return;"
            +"var r=el.getBoundingClientRect();"
            +"if(!r.width||!r.height||r.bottom<=0||r.top>=innerHeight)return;"
            +"if(!dialog && (r.width<innerWidth*.35 || r.height<innerHeight*.12))return;"
            +"if(!dialog && el.querySelector('main,article,video'))return;"
            +"if(el.tagName==='DIALOG' && el.open)el.close();"
            +"el.style.setProperty('display','none','important');count++;});"
            +"if(count)[document.body,document.documentElement].forEach(function(el){"
            +"el.style.setProperty('overflow-y','auto','important');});return count;})()",
            n->say("0".equals(n)?"No overlay found":"Reload to restore hidden items"));
    }
    void showUrl(String url){
        address.setText(url);
        address.setSelection(0);
        star.setText(index(url)<0?"☆":"★");
    }
    void closePage(){
        if(web!=null){
            root.removeView(web);
            web.destroy(); web=null;
        }
        blocking=true; updateMeter();
        home.setVisibility(View.VISIBLE);
        root.requestFocus(); showUrl("");
    }
    @Override public void onBackPressed(){
        if(web==null)super.onBackPressed();
        else if(web.canGoBack())web.goBack();
        else closePage();
    }
    @Override protected void onDestroy(){closePage();super.onDestroy();}
    int index(String url){
        for(int i=0;i<sites.length();i++)
            if(sites.optJSONArray(i).optString(1).equals(url))return i;
        return -1;
    }
    void persist(){
        prefs.edit().putString("sites",sites.toString()).apply();
        tiles();
    }
    void save(){
        if(web==null||web.getUrl()==null||!valid(web.getUrl())){say("Open a website first");return;}
        String url=web.getUrl();
        if(index(url)>=0){say("Already saved");return;}
        String title=web.getTitle();
        sites.put(new JSONArray().put(title==null?Uri.parse(url).getHost():title).put(url));
        persist();star.setText("★");say("Saved to Home");
    }
    void tiles(){
        int w=((View)grid.getParent()).getWidth();
        if(w==0)return;
        grid.removeAllViews();
        int columns=Math.max(1,w/dp(155));
        grid.setColumnCount(columns);
        if(sites.length()==0){
            TextView note=new TextView(this);
            note.setGravity(Gravity.CENTER);
            note.setText("Open a website and tap ☆ to save it here.");
            grid.addView(note,new GridLayout.LayoutParams(GridLayout.spec(0),GridLayout.spec(0,columns)));
            note.getLayoutParams().width=w;
            note.getLayoutParams().height=dp(90);
        }
        for(int i=0;i<sites.length();i++){
            final int n=i;
            JSONArray item=sites.optJSONArray(i);
            Button b=button(grid,item.optString(0),()->open(item.optString(1)));
            b.setMaxLines(3);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.getLayoutParams().width=w/columns;
            b.getLayoutParams().height=dp(90);
            b.setOnLongClickListener(v->{edit(n);return true;});
        }
    }
    void edit(int n){
        JSONArray item=sites.optJSONArray(n);
        new AlertDialog.Builder(this).setTitle(item.optString(1))
            .setItems(new String[]{"Rename","Move earlier","Move later","Delete"},(dialog,choice)->{
                if(choice==0){
                    EditText name=new EditText(this);
                    name.setText(item.optString(0));
                    new AlertDialog.Builder(this).setView(name).setPositiveButton("Save",(d,k)->{
                        String label=name.getText().toString().trim();
                        if(!label.isEmpty()){
                            try { item.put(0,label); persist(); }
                            catch(org.json.JSONException e){say("Rename failed");}
                        }
                    }).setNegativeButton("Cancel",null).show();
                }else if(choice==3){
                    new AlertDialog.Builder(this).setMessage("Delete this bookmark?")
                        .setPositiveButton("Delete",(d,k)->{sites.remove(n);persist();})
                        .setNegativeButton("Cancel",null).show();
                }else{
                    int target=n+(choice==1?-1:1);
                    if(target<0||target>=sites.length())return;
                    JSONArray sorted=new JSONArray();
                    for(int i=0;i<sites.length();i++)
                        sorted.put(sites.optJSONArray(i==n?target:i==target?n:i));
                    sites=sorted;persist();
                }
            }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        try{
            if(request==2){
                try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                    out.write(sites.toString().getBytes("UTF-8"));
                }
                say("Bookmarks exported");
            }else if(request==1){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                try(InputStream in=getContentResolver().openInputStream(data.getData())){
                    byte[] chunk=new byte[4096];
                    int count;
                    while((count=in.read(chunk))!=-1){
                        if(buf.size()+count>2000000)throw new IOException();
                        buf.write(chunk,0,count);
                    }
                }
                JSONArray list=new JSONArray(buf.toString("UTF-8"));
                int before=sites.length();
                for(int i=0;i<list.length()&&sites.length()<1000;i++){
                    JSONArray entry=list.optJSONArray(i);
                    if(entry==null)continue;
                    String url=entry.optString(1);
                    if(valid(url)&&index(url)<0)sites.put(new JSONArray().put(entry.optString(0,url)).put(url));
                }
                persist();say((sites.length()-before)+" bookmarks added");
            }
        }catch(Exception e){say("Could not read or write FreeSurf backup");}
    }
}
