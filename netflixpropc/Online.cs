using System;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Threading;
using System.Threading.Tasks;
using System.Text;
using System.Linq;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using System.Collections.Generic;
using Map=System.Collections.Generic.Dictionary<string,object>;

partial class Desktop {
    readonly JavaScriptSerializer codec=new JavaScriptSerializer{MaxJsonLength=10000000};
    readonly HttpClient api=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false,UseCookies=false,AutomaticDecompression=DecompressionMethods.GZip|DecompressionMethods.Deflate}){Timeout=TimeSpan.FromSeconds(16),MaxResponseContentBufferSize=9000000};
    readonly HttpClient streamApi=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false,UseCookies=false,AutomaticDecompression=DecompressionMethods.GZip|DecompressionMethods.Deflate}){Timeout=TimeSpan.FromSeconds(60)};
    readonly SemaphoreSlim refreshLock=new SemaphoreSlim(1);
    const string streamUA="Mozilla/5.0 (Linux; Android 16; sdk_gphone64_x86_64 Build/BE2A.250530.026.D1; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/133.0.6943.137 Mobile Safari/537.36 /OS.Gatu v3.0";
    const string newTvUA="Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/133.0.0.0 Mobile Safari/537.36 /OS.GatuNewTV v1.0";
    const string providerBaseDefault="https://net89.cc";
    const string masterHashDefault="235ca31540ab8d90fcef4a00de8a247c";
    const string masterModeDefault="ek";
    static readonly Regex waitingVideoPattern=new Regex(@"/files/220884(?:[/?.""\s]|$)",RegexOptions.IgnoreCase);
    static bool IsWaitingVideo(string value){return !String.IsNullOrEmpty(value)&&waitingVideoPattern.IsMatch(value.Replace("\\/","/"));}
    static string Md5Hex(string text){
        using(var md5=System.Security.Cryptography.MD5.Create()){
            var bytes=md5.ComputeHash(Encoding.UTF8.GetBytes(text));
            var sb=new StringBuilder(bytes.Length*2);
            foreach(byte b in bytes)sb.Append(b.ToString("x2"));
            return sb.ToString();
        }
    }
    const string db="projects/netflixpro-cca67/databases/(default)/documents";
    const string fs="https://firestore.googleapis.com/v1/"+db;
    const string service="https://npro-app.vercel.app/api/";
    static readonly object logLock=new object();
    static void LogEvent(string message){
        try{
            string dir=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"NetflixProDesktop");
            Directory.CreateDirectory(dir);
            string line=DateTime.UtcNow.ToString("o")+" "+Regex.Replace(message??"","[\r\n]+"," ")+Environment.NewLine;
            lock(logLock)File.AppendAllText(Path.Combine(dir,"desktop.log"),line);
        }catch(Exception){}
    }
    string uid,token,refresh,firebase;
    DateTime expiry;
    int generation;
    static Desktop(){ServicePointManager.SecurityProtocol|=SecurityProtocolType.Tls12;}
    static string RootFile(string path){
#if TEST
        var r=Environment.GetEnvironmentVariable("NETFLIXPRO_TEST_REPO");
        if(!String.IsNullOrEmpty(r))return Path.GetFullPath(Path.Combine(r,path));
#endif
        return Path.GetFullPath(Path.Combine(Application.StartupPath,@"..\..",path));
    }
    static string S(Map data,string name){return data!=null&&data.ContainsKey(name)?Convert.ToString(data[name]):"";}
    static Map M(Map data,string name){return data!=null&&data.ContainsKey(name)?data[name] as Map:null;}
    static object[] A(Map data,string name){
        if(data==null||!data.ContainsKey(name)||data[name]==null)return new object[0];
        var arr=data[name] as object[];if(arr!=null)return arr;
        var list=data[name] as System.Collections.ArrayList;if(list!=null)return list.ToArray();
        return new object[0];
    }
    class ServiceError:Exception {public ServiceError(string msg):base(msg){}}
    static void Check(bool ok,string msg){if(!ok)throw new ServiceError(msg);}
    async Task<Map> Call(string address,object post=null,string bearer=null,bool optional=false,string provider=null){
        using(var req=new HttpRequestMessage(post==null?HttpMethod.Get:HttpMethod.Post,address)){
            if(bearer!=null)req.Headers.Authorization=new AuthenticationHeaderValue("Bearer",bearer);
            if(provider!=null){
                req.Headers.Add("Ott",provider);
                req.Headers.Add("X-Requested-With","NetmirrorNewTV v1.0");
                req.Headers.TryAddWithoutValidation("User-Agent",newTvUA);
                req.Headers.TryAddWithoutValidation("Accept","application/json, text/plain, */*");
            }
            if(post!=null)req.Content=post as HttpContent??new StringContent(codec.Serialize(post),Encoding.UTF8,"application/json");
            using(var res=await api.SendAsync(req)){
                if(optional&&res.StatusCode==HttpStatusCode.NotFound)return null;
                if(!res.IsSuccessStatusCode){
                    if(address.StartsWith(service)){
                        try{
                            var err=codec.Deserialize<Map>(await res.Content.ReadAsStringAsync());
                            var message=S(err,"message");
                            if(message.Length>0&&message.Length<220)throw new ServiceError(message);
                        }catch(ServiceError){throw;}catch(Exception){}
                    }
                    throw new ServiceError("Request to "+req.RequestUri.Host+" failed ("+(int)res.StatusCode+").");
                }
                return codec.Deserialize<Map>(await res.Content.ReadAsStringAsync());
            }
        }
    }
    static string SessionFile {
        get {
            string dir=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"NetflixProDesktop");
            Directory.CreateDirectory(dir);return Path.Combine(dir,"session.dat");
        }
    }
    string LoadFirebaseKey(){
        string key=Environment.GetEnvironmentVariable("NETFLIXPRO_FIREBASE_KEY");
        string path=RootFile(@"app\google-services.json");
        if(String.IsNullOrEmpty(key)&&File.Exists(path)){
            var cfg=codec.Deserialize<Map>(File.ReadAllText(path));
            foreach(Map c in A(cfg,"client"))if(S(M(M(c,"client_info"),"android_client_info"),"package_name")=="com.netflixprotv.apk")
                key=S(A(c,"api_key").FirstOrDefault() as Map,"current_key");
        }
        return key;
    }
    void SaveSession(){
        try{
            if(String.IsNullOrEmpty(uid)||String.IsNullOrEmpty(refresh))return;
            var raw=Encoding.UTF8.GetBytes(codec.Serialize(new {uid,refresh}));
            var enc=System.Security.Cryptography.ProtectedData.Protect(raw,null,System.Security.Cryptography.DataProtectionScope.CurrentUser);
            File.WriteAllBytes(SessionFile,enc);
        }catch(Exception){}
    }
    void ClearSession(){
        try{if(File.Exists(SessionFile))File.Delete(SessionFile);}catch(Exception){}
    }
    async Task<object> RestoreSession(){
        if(test||!File.Exists(SessionFile))return new {uid=""};
        int g=generation;
        try{
            firebase=LoadFirebaseKey();
            if(String.IsNullOrEmpty(firebase))return new {uid=""};
            var enc=File.ReadAllBytes(SessionFile);
            var raw=System.Security.Cryptography.ProtectedData.Unprotect(enc,null,System.Security.Cryptography.DataProtectionScope.CurrentUser);
            var saved=codec.Deserialize<Map>(Encoding.UTF8.GetString(raw));
            string savedUid=S(saved,"uid"),savedRefresh=S(saved,"refresh");
            if(!Regex.IsMatch(savedUid,@"^[\w-]{1,128}$")||String.IsNullOrEmpty(savedRefresh))return new {uid=""};
            var data=await Call("https://securetoken.googleapis.com/v1/token?key="+Uri.EscapeDataString(firebase),
                new FormUrlEncodedContent(new Dictionary<string,string>{{"grant_type","refresh_token"},{"refresh_token",savedRefresh}}));
            if(g!=generation||S(data,"user_id")!=savedUid||S(data,"id_token")=="")return new {uid=""};
            uid=savedUid;token=S(data,"id_token");refresh=S(data,"refresh_token");expiry=DateTime.UtcNow.AddMinutes(50);
            SaveSession();
            return new {uid};
        }catch(Exception){
            ClearSession();
            return new {uid=""};
        }
    }
    void SignOut(){generation++;uid=token=refresh=null;if(lease!=null){lease=null;}ClearSession();}
    async Task ReleaseOnClose(){
        var claim=lease;if(claim==null||token==null)return;
        try{await Lease("release",generation);}catch(Exception){}
    }
    void Reply(object msg){if(!IsDisposed&&view.CoreWebView2!=null)view.CoreWebView2.PostWebMessageAsJson(codec.Serialize(msg));}
    async Task Login(string payload){
        SignOut();int g=generation;
        firebase=LoadFirebaseKey();
        Check(!String.IsNullOrEmpty(firebase),"Firebase is not configured.");
        var data=await Call("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key="+Uri.EscapeDataString(firebase),codec.Deserialize<Map>(payload));
        if(g!=generation)return;
        Check(Regex.IsMatch(S(data,"localId"),@"^[\w-]{1,128}$")&&S(data,"idToken")!="","Invalid session.");
        uid=S(data,"localId");token=S(data,"idToken");refresh=S(data,"refreshToken");expiry=DateTime.UtcNow.AddMinutes(50);
        SaveSession();
        Reply(new {type="auth",uid});
    }
    async Task Authenticate(int g){
        await refreshLock.WaitAsync();
        try{
            Check(g==generation&&token!=null,"Sign in to your Netflix Pro account first.");
            if(DateTime.UtcNow<expiry)return;
            var data=await Call("https://securetoken.googleapis.com/v1/token?key="+Uri.EscapeDataString(firebase),
                new FormUrlEncodedContent(new Dictionary<string,string>{{"grant_type","refresh_token"},{"refresh_token",refresh}}));
            Check(g==generation&&S(data,"user_id")==uid,"Sign in again.");
            token=S(data,"id_token");refresh=S(data,"refresh_token");expiry=DateTime.UtcNow.AddMinutes(50);
            SaveSession();
        }finally{refreshLock.Release();}
    }
    async Task Rpc(string request){
        var q=codec.Deserialize<Map>(request);var id=S(q,"id");int g=generation;
        try{
            var op=S(q,"op");var args=M(q,"args")??new Map();object result;
            if(op=="catalog")result=await Catalog(args);
            else if(op=="identity")result=IdentityLookup(args);
            else if(op=="restore")result=await RestoreSession();
            else{
                Check(!test,"Offline test profile.");
                await Authenticate(g);
                Check(S(q,"owner")=="user:"+uid,"Account changed.");
                if(op=="viewing"||op=="profiles"){
                    result=await Call(service+(op=="viewing"?"viewing/session":"profiles/sync"),args,token);
                }else if(op=="play"){
                    result=await PlayCombined(args,g);
                }else if(op=="resolve"){
                    Check(lease!=null&&lease.owner==uid&&lease.until>DateTime.UtcNow,"Verify a screen before streaming.");
                    result=await Resolve(args);
                }else if(op=="lease"||op=="renew"||op=="release")result=await Lease(op,g);
                else result=await Cloud(op,args,g);
                Check(g==generation,"Account changed.");
            }
            Reply(new {type="rpc",id,result});
        }catch(ServiceError ex){LogEvent("RPC "+S(q,"op")+" service error: "+ex.Message);Reply(new {type="rpc",id,error=ex.Message});}
        catch(Exception ex){LogEvent("RPC "+S(q,"op")+" error: "+ex.GetType().Name+": "+ex.Message);Reply(new {type="rpc",id,error=test?ex.GetType().Name+": "+ex.Message:"Service unavailable. Check the connection and try again."});}
    }
    async Task<object> Catalog(Map args){
        string key=Environment.GetEnvironmentVariable("TMDB_API_KEY");
        var gradle=RootFile(@"app\build.gradle.kts");
        if(String.IsNullOrEmpty(key)&&File.Exists(gradle))
            key=Regex.Match(File.ReadAllText(gradle),@"TMDB_API_KEY[^\r\n]*?([a-fA-F0-9]{32})").Groups[1].Value;
        Check(!String.IsNullOrEmpty(key),"TMDB_API_KEY is missing. The bundled collection is available.");
        string path=S(args,"path");
        Check(Regex.IsMatch(path,@"^(trending/all/week|search/multi|discover/(movie|tv)|(movie|tv)/(popular|top_rated|[0-9]{1,10}(/images|/season/[0-9]{1,3})?))$"),"Invalid catalog request.");
        int page; if(!int.TryParse(S(args,"page"),out page)||page<1||page>500)page=1;
        var address="https://api.themoviedb.org/3/"+path+"?api_key="+Uri.EscapeDataString(key)+(path.EndsWith("/images")?"&include_image_language=en,null":"&include_adult=false&language=en-US&page="+page);
        if(path=="search/multi")address+="&query="+Uri.EscapeDataString(S(args,"query"));
        if(path.StartsWith("discover/")){
            string genre=S(args,"genre");
            if(Regex.IsMatch(genre,@"^[0-9]{1,8}$"))address+="&with_genres="+genre;
            address+="&sort_by=popularity.desc";
        }
        if(Regex.IsMatch(path,@"/\d+$")&&!path.Contains("/season/"))address+="&append_to_response=credits,videos,recommendations,watch/providers,release_dates";
        return await Call(address);
    }
    static Map Plain(Map doc){
        var result=new Map();var fields=M(doc,"fields")??new Map();
        foreach(var item in fields){
            var v=item.Value as Map;if(v==null)continue;
            if(v.ContainsKey("stringValue"))result[item.Key]=v["stringValue"];
            if(v.ContainsKey("booleanValue"))result[item.Key]=v["booleanValue"];
            if(v.ContainsKey("integerValue"))result[item.Key]=Convert.ToInt64(v["integerValue"]);
            if(v.ContainsKey("doubleValue"))result[item.Key]=Convert.ToDouble(v["doubleValue"]);
            if(v.ContainsKey("timestampValue"))result[item.Key]=DateTimeOffset.Parse(S(v,"timestampValue")).ToUnixTimeMilliseconds();
            if(v.ContainsKey("arrayValue"))result[item.Key]=A(M(v,"arrayValue"),"values").Cast<Map>().Where(x=>x.ContainsKey("stringValue")).Select(x=>S(x,"stringValue")).ToArray();
        }
        return result;
    }
    static object Value(object v){
        if(v is bool)return new {booleanValue=v};
        if(v is string)return new {stringValue=v};
        if(v is double||v is float||v is decimal)return new {doubleValue=Convert.ToDouble(v)};
        if(v is object[])return new {arrayValue=new {values=((object[])v).Select(Value).ToArray()}};
        if(v is System.Collections.ArrayList)return new {arrayValue=new {values=((System.Collections.ArrayList)v).ToArray().Select(Value).ToArray()}};
        if(v is string[])return new {arrayValue=new {values=((string[])v).Select(s=>new {stringValue=s}).ToArray()}};
        return new {integerValue=Convert.ToInt64(v).ToString()};
    }
    static object Update(string path,Map data,Map doc,string time){
        var fields=data.ToDictionary(e=>e.Key,e=>Value(e.Value));
        var write=new Map{{"update",new {name=db+path,fields}},{"updateMask",new {fieldPaths=fields.Keys.ToArray()}},
            {"currentDocument",doc==null?(object)new {exists=false}:new {updateTime=S(doc,"updateTime")}}};
        if(time!=null)write.Add("updateTransforms",new[]{new {fieldPath=time,setToServerValue="REQUEST_TIME"}});
        return write;
    }
    string UserPath {get{return "/users/"+uid;}}
    async Task<object> Cloud(string op,Map args,int g){
        string p=S(args,"profile"),collection=S(args,"collection"),media=S(args,"media");
        if(op=="account"){
            var subscription=Plain(await Call(fs+UserPath+"/subscription/current",null,token,true));
            Check(g==generation,"Account changed.");
            var docs=await Call(fs+UserPath+"/profiles?pageSize=10",null,token);
            var items=A(docs,"documents").Cast<Map>().Select(doc=>{
                var f=Plain(doc);
                var genres=f.ContainsKey("favoriteGenres")?(f["favoriteGenres"] as string[]??new string[0]):new string[0];
                return new {id=S(doc,"name").Split('/').Last(),name=S(f,"name"),avatarUrl=S(f,"avatarUrl"),genres,kid=S(f,"isKid")=="True"||S(f,"isKids")=="True",auto=S(f,"autoplayNext")!="False",locked=S(f,"pin")!=""||S(f,"pinHash")!=""};
            }).ToArray();
            return new {items,plan=S(subscription,"planId"),status=S(subscription,"status"),expiresAt=S(subscription,"expiresAt")};
        }
        Check(Regex.IsMatch(p,@"^[A-Za-z0-9_-]{1,100}$")&&Regex.IsMatch(collection,"^(my_list|continue_watching|continue_watching_flat|desktop_ratings)$"),"Invalid collection.");
        string path=UserPath+"/profiles/"+p;
        var profile=await Call(fs+path,null,token,true);var user=Plain(profile);
        Check(g==generation&&profile!=null&&S(user,"pin")==""&&S(user,"pinHash")=="","This profile is unavailable or PIN protected.");
        if(collection=="continue_watching_flat"){
            // Read the TV app's flat users/{uid}/continue_watching mirror so both devices share one list.
            var result=new List<Map>();string cursor="";
            do{
                Check(g==generation,"Account changed.");
                var batch=await Call(fs+UserPath+"/continue_watching?pageSize=200&pageToken="+Uri.EscapeDataString(cursor),null,token);
                foreach(var doc in A(batch,"documents").Cast<Map>()){
                    var f=Plain(doc);
                    string docPid=S(f,"profileId");
                    if(docPid==""||docPid==p)result.Add(f);
                }
                cursor=S(batch,"nextPageToken");
            }while(cursor!=""&&result.Count<1000);
            return result;
        }
        path+="/"+collection;
        if(op=="read"){
            var result=new List<Map>();string cursor="";
            do{
                Check(g==generation,"Account changed.");
                var batch=await Call(fs+path+"?pageSize=200&pageToken="+Uri.EscapeDataString(cursor),null,token);
                result.AddRange(A(batch,"documents").Cast<Map>().Select(Plain));
                cursor=S(batch,"nextPageToken");
            }while(cursor!=""&&result.Count<1000);
            return result;
        }
        Check((op=="write"||op=="delete")&&Regex.IsMatch(media,@"^[0-9]{1,10}$"),"Invalid media ID.");
        var paths=new List<string>{path+"/"+media};
        if(collection=="continue_watching"){
            paths.Add(UserPath+"/continue_watching/"+p+"_"+media);
            paths.Add(UserPath+"/profiles/"+p+"/continueWatching/"+media);
        }
        var writes=new List<object>();
        if(op=="delete"){
            if(collection=="continue_watching"){
                // Write TV-compatible tombstone so offline devices cannot resurrect cleared history.
                long ts=DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
                var tomb=new Map{{"profileId",p},{"mediaId",media},{"movieId",media},{"isRemoved",true},{"lastWatchedTimestamp",ts}};
                foreach(var dest in paths){
                    Check(g==generation,"Account changed.");
                    var doc=await Call(fs+dest,null,token,true);
                    writes.Add(Update(dest,tomb,doc,"updatedAt"));
                }
            }else{
                foreach(var dest in paths){
                    Check(g==generation,"Account changed.");
                    var doc=await Call(fs+dest,null,token,true);
                    if(doc!=null)writes.Add(new Map{{"delete",db+dest},{"currentDocument",new {updateTime=S(doc,"updateTime")}}});
                }
            }
            if(writes.Count>0){Check(g==generation,"Account changed.");await Call(fs+":commit",new {writes},token);}
            return true;
        }
        var data=M(args,"data");data["profileId"]=p;data["mediaId"]=media;
        for(int i=0;i<paths.Count;i++){
            var dest=paths[i];
            Check(g==generation,"Account changed.");
            var doc=await Call(fs+dest,null,token,true);
            if(i==0&&collection=="continue_watching"&&Number(Plain(doc),"lastWatchedTimestamp")>Convert.ToInt64(data["lastWatchedTimestamp"]))return false;
            writes.Add(Update(dest,data,doc,"updatedAt"));
        }
        Check(g==generation,"Account changed.");
        await Call(fs+":commit",new {writes},token);return true;
    }
    Dictionary<string,List<object>> identityCache;
    readonly object identityLock=new object();
    object IdentityLookup(Map args){
        string type=S(args,"type"),tmdb=S(args,"tmdb");
        Check((type=="movie"||type=="tv")&&Regex.IsMatch(tmdb,@"^[1-9][0-9]{0,9}$"),"Invalid identity lookup.");
        lock(identityLock){
            if(identityCache==null){
                identityCache=new Dictionary<string,List<object>>();
                var files=new[]{new[]{RootFile(@"catalogs\provider-identities.json"),"nativeRows"},new[]{RootFile(@"app\src\main\assets\public-provider-route-seeds.json"),"rows"}};
                foreach(var entry in files){
                    if(!File.Exists(entry[0]))continue;
                    try{
                        var root=codec.Deserialize<Map>(File.ReadAllText(entry[0]));
                        foreach(object rowObj in A(root,entry[1])){
                            var row=rowObj as System.Collections.ArrayList;
                            object[] arr=row!=null?row.ToArray():rowObj as object[];
                            if(arr==null||arr.Length<4)continue;
                            string t=Convert.ToString(arr[0]),m=Convert.ToString(arr[1]),ott=Convert.ToString(arr[2]),cid=Convert.ToString(arr[3]);
                            if(!Regex.IsMatch(ott,"^(nf|hs|pv)$")||!Regex.IsMatch(cid,@"^[a-zA-Z0-9]{5,40}$"))continue;
                            string k=t+":"+m;
                            List<object> list;if(!identityCache.TryGetValue(k,out list)){list=new List<object>();identityCache[k]=list;}
                            if(!list.Cast<Map>().Any(x=>S(x,"provider")==ott&&S(x,"content")==cid))
                                list.Add(new Map{{"provider",ott},{"content",cid}});
                        }
                    }catch(Exception){}
                }
            }
            List<object> hits;
            if(!identityCache.TryGetValue(type+":"+tmdb,out hits))hits=new List<object>();
            return new {candidates=hits.ToArray()};
        }
    }

    sealed class Claim {public string path,owner,device,proof;public DateTime until;}
    Claim lease;
    readonly SemaphoreSlim gate=new SemaphoreSlim(1);
    static long Number(Map doc,string name){long n;long.TryParse(S(doc,name),out n);return n;}
    static string Device(){
        string dir=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"NetflixProDesktop");
        Directory.CreateDirectory(dir);string file=Path.Combine(dir,"screen.id");
        if(!File.Exists(file))File.WriteAllText(file,Guid.NewGuid().ToString("N")+Guid.NewGuid().ToString("N"));
        string id=File.ReadAllText(file);Check(Regex.IsMatch(id,"^[0-9a-f]{64}$"),"Invalid device registration.");return id;
    }
    async Task<object> Lease(string op,int g){
        await gate.WaitAsync();
        try{
            Check(g==generation,"Account changed.");
            var claim=lease;var device=Device();
            if(op=="release"||op=="renew"){
                if(claim==null||claim.owner!=uid){Check(op=="release","Screen lease expired.");return false;}
                var old=await Call(fs+claim.path,null,token,true);
                Check(g==generation&&S(Plain(old),"leaseToken")==claim.proof,"This screen is no longer active.");
                var change=Update(claim.path,new Map{{"released",op=="release"}},old,"lastHeartbeat");
                await Call(fs+":commit",new {writes=new[]{change}},token);
                if(op=="release")lease=null;else claim.until=DateTime.UtcNow.AddSeconds(40);
                return true;
            }
            var plan=Plain(await Call(fs+UserPath+"/subscription/current",null,token,true));
            var kind=S(plan,"planId");int screens=kind=="plan_premium"?4:kind=="plan_standard"?2:kind=="plan_basic"?1:0;
            var now=DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
            Check(g==generation&&screens>0&&Regex.IsMatch(S(plan,"status").ToUpperInvariant(),"^(ACTIVE|GRACE_PERIOD)$")&&Number(plan,"expiresAt")>now-172800000,"An active TV-compatible plan is required.");
            if(screens==1){
                var binding=Plain(await Call(fs+UserPath+"/device_binding/current",null,token,true));
                Check(S(binding,"deviceId")==device,"This single-device plan needs a matching registered device. No device binding was changed.");
            }
            for(int i=0;i<screens;i++){
                Check(g==generation,"Account changed.");
                var path=UserPath+"/stream_slots/"+i;
                var doc=await Call(fs+path,null,token,true);var data=Plain(doc);
                if(doc!=null&&S(data,"released")!="True"&&Number(data,"lastHeartbeat")>now-45000&&(claim==null||S(data,"leaseToken")!=claim.proof))continue;
                var next=new Claim{owner=uid,path=path,device=device,proof=Guid.NewGuid().ToString(),until=DateTime.UtcNow.AddSeconds(40)};
                var write=Update(path,new Map{{"deviceId",device},{"deviceType","tv"},{"released",false},{"leaseToken",next.proof}},doc,"lastHeartbeat");
                Check(g==generation,"Account changed.");
                await Call(fs+":commit",new {writes=new[]{write}},token);
                Check(g==generation,"Account changed.");lease=next;return true;
            }
            throw new ServiceError("All screens are in use. Stop another stream and try again.");
        }finally{gate.Release();}
    }
    static string Normalize(string s){return Regex.Replace(s.ToLowerInvariant(),@"[^\p{L}\p{N}]","");}
    static int LabelNumber(string s){int n;int.TryParse(Regex.Match(s,@"\d+").Value,out n);return n;}
    static string Episode(Map data,int season,int number,bool verified){
        var ids=new HashSet<string>();
        foreach(Map row in A(data,"episodes")){
            var m=Regex.Match(S(row,"ep").Trim(),@"(?i)^(?:s(\d+)\s*)?(?:episode|ep|e)?\s*(\d+)$");
            if(!m.Success||int.Parse(m.Groups[2].Value)!=number)continue;
            int s=LabelNumber(S(row,"s")),embedded=LabelNumber(m.Groups[1].Value);
            if((s!=0&&s!=season)||(embedded!=0&&embedded!=season)||(!verified&&s==0&&embedded==0))continue;
            ids.Add(S(row,"id"));
        }
        Check(ids.Count<=1,"Ambiguous episode ID.");return ids.FirstOrDefault();
    }
    HttpListener proxy;
    int proxyPort;
    string proxySecret;
    string activeReferer="https://net89.cc/";
    string activeOrigin="https://net89.cc";
    string activeStreamUA=streamUA;
    string activeRequestedWith="app.netmirror.netmirrornew";
    readonly object proxyLock=new object();
    static bool AllowedStreamUri(Uri uri){
        return uri!=null&&uri.Scheme=="https"&&uri.Port==443&&uri.UserInfo==""&&!uri.IsLoopback&&uri.HostNameType==UriHostNameType.Dns;
    }
    static bool AllowedRefererHost(string host){
        if(String.IsNullOrEmpty(host))return false;
        host=host.ToLowerInvariant();
        return Regex.IsMatch(host,@"^(net[0-9]{1,3}\.cc|netmirror\.(gg|app)|mobidetect\.art|tv\.imgcdn\.kim)$");
    }
    static string B64UrlEncode(string s){
        return Convert.ToBase64String(Encoding.UTF8.GetBytes(s)).TrimEnd('=').Replace('+','-').Replace('/','_');
    }
    static string B64UrlDecode(string s){
        s=s.Replace('-','+').Replace('_','/');
        switch(s.Length%4){case 2:s+="==";break;case 3:s+="=";break;}
        return Encoding.UTF8.GetString(Convert.FromBase64String(s));
    }
    string ProxyLink(string rawUrl,bool isMaster){
        return "http://127.0.0.1:"+proxyPort+"/"+proxySecret+"/"+(isMaster?"master.m3u8":"p")+"?u="+B64UrlEncode(rawUrl);
    }
    void StopStreamProxy(){
        lock(proxyLock){
            try{if(proxy!=null){proxy.Stop();proxy.Close();proxy=null;}}catch(Exception){}
        }
    }
    string EnsureStreamProxy(string referer,string targetUrl,string ua=null,string requestedWith=null){
        lock(proxyLock){
            Uri ru;
            activeReferer=referer;
            activeOrigin=Uri.TryCreate(referer,UriKind.Absolute,out ru)?(ru.Scheme+"://"+ru.Host):"https://net89.cc";
            activeStreamUA=ua??streamUA;
            activeRequestedWith=requestedWith??"app.netmirror.netmirrornew";
            if(proxy==null){
                var tcp=new System.Net.Sockets.TcpListener(IPAddress.Loopback,0);
                tcp.Start();proxyPort=((IPEndPoint)tcp.LocalEndpoint).Port;tcp.Stop();
                proxySecret=Guid.NewGuid().ToString("N");
                proxy=new HttpListener();
                proxy.Prefixes.Add("http://127.0.0.1:"+proxyPort+"/"+proxySecret+"/");
                proxy.Start();
                var listener=proxy;
                Task.Run(()=>ProxyLoop(listener));
                LogEvent("Stream proxy started on 127.0.0.1:"+proxyPort);
            }
        }
        return ProxyLink(targetUrl,true);
    }
    async Task ProxyLoop(HttpListener listener){
        while(listener.IsListening){
            HttpListenerContext ctx;
            try{ctx=await listener.GetContextAsync();}catch(Exception){break;}
            var _=Task.Run(()=>HandleProxy(ctx));
        }
    }
    string RewritePlaylist(string body,Uri baseUri){
        var sb=new StringBuilder(body.Length+256);
        foreach(var rawLine in body.Split('\n')){
            string line=rawLine.TrimEnd('\r');
            string trimmed=line.Trim();
            if(trimmed.Length==0){sb.Append(line).Append('\n');continue;}
            if(trimmed.StartsWith("#")){
                string rewritten=Regex.Replace(line,@"URI=""([^""]+)""",m=>{
                    Uri resolved;
                    if(Uri.TryCreate(baseUri,m.Groups[1].Value,out resolved)&&AllowedStreamUri(resolved))
                        return "URI=\""+ProxyLink(resolved.AbsoluteUri,false)+"\"";
                    return m.Value;
                });
                sb.Append(rewritten).Append('\n');
            }else{
                Uri resolved;
                if(Uri.TryCreate(baseUri,trimmed,out resolved)&&AllowedStreamUri(resolved))
                    sb.Append(ProxyLink(resolved.AbsoluteUri,false)).Append('\n');
                else sb.Append(line).Append('\n');
            }
        }
        return sb.ToString();
    }
    async Task<HttpResponseMessage> SendStreamRequest(Uri target,string rangeHeader){
        Uri current=target;
        for(int hops=0;hops<4;hops++){
            var req=new HttpRequestMessage(HttpMethod.Get,current);
            req.Headers.TryAddWithoutValidation("User-Agent",activeStreamUA);
            req.Headers.TryAddWithoutValidation("Referer",activeReferer);
            if(!String.IsNullOrEmpty(activeOrigin))req.Headers.TryAddWithoutValidation("Origin",activeOrigin);
            if(!String.IsNullOrEmpty(activeRequestedWith))req.Headers.TryAddWithoutValidation("X-Requested-With",activeRequestedWith);
            if(!String.IsNullOrEmpty(rangeHeader))req.Headers.TryAddWithoutValidation("Range",rangeHeader);
            var res=await streamApi.SendAsync(req,HttpCompletionOption.ResponseHeadersRead);
            int code=(int)res.StatusCode;
            if((code==301||code==302||code==303||code==307||code==308)&&res.Headers.Location!=null){
                Uri next;
                bool ok=Uri.TryCreate(current,res.Headers.Location,out next)&&AllowedStreamUri(next);
                res.Dispose();
                if(!ok)throw new ServiceError("Blocked stream redirect.");
                current=next;continue;
            }
            return res;
        }
        throw new ServiceError("Too many stream redirects.");
    }
    async Task HandleProxy(HttpListenerContext ctx){
        var resp=ctx.Response;
        try{
            resp.Headers.Add("Access-Control-Allow-Origin","*");
            resp.Headers.Add("Access-Control-Allow-Headers","Range");
            resp.Headers.Add("Access-Control-Expose-Headers","Content-Length, Content-Range, Accept-Ranges");
            if(ctx.Request.HttpMethod=="OPTIONS"){resp.StatusCode=204;resp.Close();return;}
            if(!test&&(lease==null||lease.owner!=uid||lease.until<=DateTime.UtcNow)){
                resp.StatusCode=403;resp.Close();return;
            }
            string rawEncoded=ctx.Request.QueryString["u"];
            if(String.IsNullOrEmpty(rawEncoded)){resp.StatusCode=400;resp.Close();return;}
            Uri target;
            if(!Uri.TryCreate(B64UrlDecode(rawEncoded),UriKind.Absolute,out target)||!AllowedStreamUri(target)){
                resp.StatusCode=400;resp.Close();return;
            }
            using(var upstream=await SendStreamRequest(target,ctx.Request.Headers["Range"])){
                resp.StatusCode=(int)upstream.StatusCode;
                string ct=upstream.Content.Headers.ContentType!=null?upstream.Content.Headers.ContentType.MediaType:"";
                string path=upstream.RequestMessage.RequestUri.AbsolutePath;
                bool isPlaylist=path.EndsWith(".m3u8",StringComparison.OrdinalIgnoreCase)||ct.IndexOf("mpegurl",StringComparison.OrdinalIgnoreCase)>=0;
                if(upstream.IsSuccessStatusCode&&isPlaylist){
                    string text=await upstream.Content.ReadAsStringAsync();
                    if(text.Length>4000000){resp.StatusCode=502;resp.Close();return;}
                    byte[] bytes=Encoding.UTF8.GetBytes(RewritePlaylist(text,upstream.RequestMessage.RequestUri));
                    resp.ContentType="application/vnd.apple.mpegurl";
                    resp.ContentLength64=bytes.Length;
                    await resp.OutputStream.WriteAsync(bytes,0,bytes.Length);
                }else{
                    if(path.EndsWith(".vtt",StringComparison.OrdinalIgnoreCase))resp.ContentType="text/vtt; charset=utf-8";
                    else if(!String.IsNullOrEmpty(ct))resp.ContentType=ct;
                    if(upstream.Content.Headers.ContentLength.HasValue)resp.ContentLength64=upstream.Content.Headers.ContentLength.Value;
                    IEnumerable<string> cr;
                    if(upstream.Content.Headers.TryGetValues("Content-Range",out cr))resp.Headers.Add("Content-Range",String.Join(",",cr));
                    IEnumerable<string> ar;
                    if(upstream.Headers.TryGetValues("Accept-Ranges",out ar))resp.Headers.Add("Accept-Ranges",String.Join(",",ar));
                    using(var s=await upstream.Content.ReadAsStreamAsync())await s.CopyToAsync(resp.OutputStream);
                }
            }
        }catch(HttpListenerException){
        }catch(IOException){
        }catch(Exception ex){
            LogEvent("Proxy error: "+ex.GetType().Name+": "+ex.Message);
            try{resp.StatusCode=502;}catch(Exception){}
        }finally{try{resp.Close();}catch(Exception){}}
    }
    async Task<string> FetchProviderManifest(Uri target,string referer,string ua,string requestedWith){
        Uri ru;
        string origin=Uri.TryCreate(referer,UriKind.Absolute,out ru)?(ru.Scheme+"://"+ru.Host):"https://net89.cc";
        var req=new HttpRequestMessage(HttpMethod.Get,target);
        req.Headers.TryAddWithoutValidation("User-Agent",ua);
        req.Headers.TryAddWithoutValidation("Referer",referer);
        req.Headers.TryAddWithoutValidation("Origin",origin);
        if(!String.IsNullOrEmpty(requestedWith))req.Headers.TryAddWithoutValidation("X-Requested-With",requestedWith);
        using(var res=await api.SendAsync(req)){
            if(!res.IsSuccessStatusCode)return null;
            string body=await res.Content.ReadAsStringAsync();
            if(String.IsNullOrEmpty(body)||!body.TrimStart().StartsWith("#EXTM3U"))return null;
            if(IsWaitingVideo(body)||IsWaitingVideo(target.AbsoluteUri))return null;
            if(body.IndexOf("in=unknown",StringComparison.OrdinalIgnoreCase)>=0)return null;
            if(body.IndexOf("#EXT-X-STREAM-INF:",StringComparison.Ordinal)<0&&body.IndexOf("#EXTINF:",StringComparison.Ordinal)<0)return null;
            return body;
        }
    }
    string BuildSignedMaster(string baseUrl,string provider,string contentId,string sourcePath=null){
        string prefix=provider=="nf"?"/mobile":"/mobile/"+provider;
        Uri baseUri=new Uri(baseUrl);
        Uri raw=String.IsNullOrEmpty(sourcePath)?new Uri(baseUri,prefix+"/hls/"+contentId+".m3u8"):new Uri(baseUri,sourcePath);
        string ts=DateTimeOffset.UtcNow.ToUnixTimeSeconds().ToString();
        string sig=masterHashDefault+"::"+Md5Hex(ts+contentId)+"::"+ts+"::"+masterModeDefault+"::m";
        var query=new List<string>{"in="+Uri.EscapeDataString(sig)};
        string existing=raw.Query.TrimStart('?');
        bool hasHd=false,hasLang=false,hasHp=false;
        foreach(var part in existing.Split(new[]{'&'},StringSplitOptions.RemoveEmptyEntries)){
            var kv=part.Split(new[]{'='},2);
            string k=kv[0].ToLowerInvariant();
            if(k=="in")continue;
            if(k=="hd")hasHd=true;
            if(k=="lang")hasLang=true;
            if(k=="hp")hasHp=true;
            query.Add(part);
        }
        if(!hasHd)query.Add("hd=off");
        if(!hasLang)query.Add("lang=eng");
        if(!hasHp)query.Add("hp=yes");
        return new UriBuilder(raw){Query=String.Join("&",query)}.Uri.AbsoluteUri;
    }
    readonly Dictionary<string,string> verifiedEpisodeCache=new Dictionary<string,string>();
    readonly Dictionary<string,Tuple<string,string>> verifiedShowCache=new Dictionary<string,Tuple<string,string>>();
    async Task<object> PlayCombined(Map args,int g){
        string type=S(args,"type")=="tv"?"tv":"movie";
        string tmdb=S(args,"tmdb"),title=S(args,"title"),year=S(args,"year");
        int season=type=="tv"?Math.Max(1,(int)Number(args,"season")):0;
        int episode=type=="tv"?Math.Max(1,(int)Number(args,"episode")):0;
        Check(title.Length>0&&Regex.IsMatch(tmdb,@"^[1-9][0-9]{0,9}$"),"Missing title identity.");
        // Run screen-lease verification in parallel with candidate lookup & manifest resolution.
        // Playback URL is never returned unless the lease check succeeds.
        Task<object> leaseTask=(lease!=null&&lease.owner==uid&&lease.until>DateTime.UtcNow.AddSeconds(5))
            ?Task.FromResult<object>(true)
            :Lease("lease",g);
        Task<object> resolveTask=Task.Run(async ()=>{
            var candidates=new List<Map>();
            string showKey=type+":"+tmdb;
            Tuple<string,string> cachedShow;
            lock(verifiedEpisodeCache){
                if(verifiedShowCache.TryGetValue(showKey,out cachedShow))
                    candidates.Add(new Map{{"provider",cachedShow.Item1},{"content",cachedShow.Item2}});
            }
            var lookup=(Map)codec.DeserializeObject(codec.Serialize(IdentityLookup(new Map{{"type",type},{"tmdb",tmdb}})));
            foreach(Map c in A(lookup,"candidates")){
                if(!candidates.Any(x=>S(x,"provider")==S(c,"provider")&&S(x,"content")==S(c,"content")))
                    candidates.Add(c);
            }
            string lastErr="No verified stream available.";
            foreach(var cand in candidates.Take(6)){
                try{
                    return await Resolve(new Map{{"provider",S(cand,"provider")},{"content",S(cand,"content")},{"title",title},{"year",year},{"season",season},{"episode",episode}});
                }catch(Exception ex){lastErr=ex.Message;}
            }
            // Fallback: live provider search (handles series where catalog ID points to a single season, e.g. Beast Games).
            foreach(var ott in new[]{"nf","pv"}){
                try{
                    var found=await SearchProviderIds(ott,title,year,type);
                    foreach(var fid in found.Take(3)){
                        try{
                            var res=await Resolve(new Map{{"provider",ott},{"content",fid},{"title",title},{"year",year},{"season",season},{"episode",episode}});
                            lock(verifiedEpisodeCache){verifiedShowCache[showKey]=Tuple.Create(ott,fid);}
                            return res;
                        }catch(Exception ex){lastErr=ex.Message;}
                    }
                }catch(Exception){}
            }
            bool theatricalHint=false;
            if(type=="movie"){
                try{
                    var info=await Catalog(new Map{{"path","movie/"+tmdb}}) as Map;
                    if(info!=null){
                        string rdTop=S(info,"release_date");
                        if(rdTop.Length>=10&&String.CompareOrdinal(rdTop.Substring(0,10),DateTime.UtcNow.ToString("yyyy-MM-dd"))>0)
                            throw new ServiceError("“"+title+"” releases on "+rdTop.Substring(0,10)+".");
                        bool hasDigital=false,hasTheater=false;
                        foreach(Map country in A(M(info,"release_dates"),"results")){
                            foreach(Map rd in A(country,"release_dates")){
                                int rt=(int)Number(rd,"type");
                                string rdate=S(rd,"release_date");
                                if(rdate.Length>=10&&String.CompareOrdinal(rdate.Substring(0,10),DateTime.UtcNow.ToString("yyyy-MM-dd"))<=0){
                                    if(rt==4||rt==5||rt==6)hasDigital=true;
                                    if(rt==3||rt==2)hasTheater=true;
                                }
                            }
                        }
                        if(hasTheater&&!hasDigital)theatricalHint=true;
                    }
                }catch(ServiceError){throw;}catch(Exception){}
            }
            throw new ServiceError(theatricalHint?("“"+title+"” is currently in theaters and not yet available to stream."):lastErr);
        });
        await Task.WhenAll(leaseTask,resolveTask);
        Check(g==generation&&lease!=null&&lease.owner==uid&&lease.until>DateTime.UtcNow,"Screen lease expired.");
        return resolveTask.Result;
    }
    async Task<List<string>> SearchProviderIds(string provider,string title,string year,string type){
        var ids=new List<string>();
        string prefix=provider=="nf"?"/mobile":"/mobile/"+provider;
        var req=new HttpRequestMessage(HttpMethod.Get,providerBaseDefault+prefix+"/search.php?s="+Uri.EscapeDataString(title));
        req.Headers.TryAddWithoutValidation("User-Agent",streamUA);
        req.Headers.TryAddWithoutValidation("Origin",providerBaseDefault);
        req.Headers.TryAddWithoutValidation("Referer",providerBaseDefault+"/");
        req.Headers.TryAddWithoutValidation("X-Requested-With","XMLHttpRequest");
        using(var res=await api.SendAsync(req)){
            if(!res.IsSuccessStatusCode)return ids;
            string body=await res.Content.ReadAsStringAsync();
            var data=codec.DeserializeObject(body) as Map;
            if(data==null||S(data,"status")=="n"||S(data,"head")=="Top Searches")return ids;
            string target=Normalize(title);
            foreach(Map row in A(data,"searchResult")){
                string cid=S(row,"id");
                if(!Regex.IsMatch(cid,@"^[a-zA-Z0-9]{5,40}$"))continue;
                string rawT=Regex.Replace(S(row,"t"),@"\s*\(\d{4}\)\s*$","");
                if(Normalize(rawT)!=target)continue;
                string ry=S(row,"y").Trim();
                if(type=="movie"&&ry!=""&&year!=""&&ry!=year)continue;
                if(!ids.Contains(cid))ids.Add(cid);
            }
        }
        return ids;
    }
    async Task<object> Resolve(Map args){
        const string newTvRoot="https://tv.imgcdn.kim/newtv/";
        var provider=S(args,"provider");string id=S(args,"content"),title=S(args,"title");
        Check(Regex.IsMatch(provider,"^(nf|hs|pv)$")&&Regex.IsMatch(id,"^[a-zA-Z0-9]{5,40}$")&&title.Length>0,"No confirmed provider identity.");
        int season=(int)Number(args,"season"),episode=(int)Number(args,"episode");
        if(season>0){
            string epCacheKey=provider+":"+id+":s"+season+"e"+episode;
            string cachedEp=null;
            lock(verifiedEpisodeCache){verifiedEpisodeCache.TryGetValue(epCacheKey,out cachedEp);}
            if(cachedEp!=null){
                id=cachedEp;
            }else{
                string showId=id;
                var post=await Call(newTvRoot+"post.php?id="+showId,null,null,false,provider);
                if(Normalize(S(post,"title"))!=Normalize(title)||S(post,"type")!="t"){
                    // Catalog ID may point to a single season (e.g. Prime Video); try provider search once for the parent show.
                    var altIds=await SearchProviderIds(provider,title,S(args,"year"),"tv");
                    bool matched=false;
                    foreach(var alt in altIds.Take(3)){
                        if(alt==showId)continue;
                        var altPost=await Call(newTvRoot+"post.php?id="+alt,null,null,false,provider);
                        if(Normalize(S(altPost,"title"))==Normalize(title)&&S(altPost,"type")=="t"){
                            post=altPost;showId=alt;matched=true;break;
                        }
                    }
                    Check(matched,"Series identity did not match.");
                }
                id=Episode(post,season,episode,false);
                if(id==null){
                    var ids=A(post,"season").Concat(A(post,"seasons")).Cast<Map>().Where(v=>LabelNumber(S(v,"s"))==season).Select(v=>S(v,"id")).Distinct().ToArray();
                    Check(ids.Length==1&&Regex.IsMatch(ids[0],"^[a-zA-Z0-9]{5,40}$"),"Season unavailable.");
                    for(int i=1;i<=30;i++){
                        var page=await Call(newTvRoot+"episodes.php?id="+ids[0]+"&page="+i,null,null,false,provider);
                        id=Episode(page,season,episode,true);if(id!=null||S(page,"nextPageShow")!="1")break;
                    }
                }
                Check(id!=null&&Regex.IsMatch(id,"^[a-zA-Z0-9]{5,40}$"),"Episode unavailable.");
                lock(verifiedEpisodeCache){verifiedEpisodeCache[epCacheKey]=id;}
            }
        }
        // Primary route matching Android TV PublicPlaybackResolver + ProviderMasterRequest (net89.cc).
        string baseUrl=providerBaseDefault;
        string referer=baseUrl+"/";
        string prefix=provider=="nf"?"/mobile":"/mobile/"+provider;
        string sourcePath=null;
        try{
            long tm=DateTimeOffset.UtcNow.ToUnixTimeSeconds();
            var preq=new HttpRequestMessage(HttpMethod.Get,baseUrl+prefix+"/playlist.php?id="+Uri.EscapeDataString(id)+"&t="+Uri.EscapeDataString(title)+"&tm="+tm);
            preq.Headers.TryAddWithoutValidation("User-Agent",streamUA);
            preq.Headers.TryAddWithoutValidation("Origin",baseUrl);
            preq.Headers.TryAddWithoutValidation("Referer",referer);
            preq.Headers.TryAddWithoutValidation("X-Requested-With","XMLHttpRequest");
            using(var pres=await api.SendAsync(preq)){
                if(pres.IsSuccessStatusCode){
                    string pbody=await pres.Content.ReadAsStringAsync();
                    var parsed=codec.DeserializeObject(pbody);
                    Map item=parsed as Map;
                    if(item==null){
                        var arr=parsed as System.Collections.ArrayList;
                        if(arr!=null&&arr.Count>0)item=arr[0] as Map;
                    }
                    if(item!=null){
                        foreach(Map src in A(item,"sources")){
                            string f=S(src,"file");
                            if(f.Length>0){sourcePath=f;break;}
                        }
                    }
                }
            }
        }catch(Exception){}
        string masterUrl=BuildSignedMaster(baseUrl,provider,id,sourcePath);
        string body=await FetchProviderManifest(new Uri(masterUrl),referer,streamUA,"app.netmirror.netmirrornew");
        if(body!=null){
            string proxied=EnsureStreamProxy(referer,masterUrl,streamUA,"app.netmirror.netmirrornew");
            LogEvent("Resolved primary net89.cc "+provider+":"+id+" season="+season+" ep="+episode);
            return new {url=proxied};
        }
        // Fallback: NewTV API (only if it returns a real stream, never the /files/220884 waiting video).
        var result=await Call(newTvRoot+"player.php?id="+id,null,null,false,provider);
        Check(Regex.IsMatch(S(result,"status").ToLowerInvariant(),"^(otp|y|true|success|ok|1|)$")&&Regex.IsMatch(S(result,"error").ToLowerInvariant(),"^(false|0|)$"),"Streaming provider did not grant playback.");
        Check((S(result,"ott")==""||S(result,"ott")==provider)&&(S(result,"id")==""||S(result,"id")==id),"Playback identity mismatch.");
        string rawYear=S(result,"year").Trim(),rawEp=S(result,"ep").Trim(),rawType=S(result,"type").Trim().ToLowerInvariant(),expectedYear=S(args,"year").Trim();
        if(season==0){
            bool epIsYear=Regex.IsMatch(rawEp,@"^[0-9]{4}$");
            string actualYear=rawYear!=""?rawYear:(epIsYear?rawEp:"");
            Check(Normalize(S(result,"title"))==Normalize(title)&&(rawEp==""||epIsYear)&&(rawType==""||Regex.IsMatch(rawType,"^(m|movie|film)$"))&&(actualYear==""||expectedYear==""||actualYear==expectedYear),"Movie identity mismatch.");
        }else{
            var sm=Regex.Match(rawEp,@"(?i)\bS([0-9]+)\b");
            var em=Regex.Match(rawEp,@"(?i)\bE([0-9]+)\b");
            int resSeason=S(result,"s")!=""?LabelNumber(S(result,"s")):(sm.Success?int.Parse(sm.Groups[1].Value):0);
            int resEp=em.Success?int.Parse(em.Groups[1].Value):LabelNumber(rawEp);
            Check((resSeason==0||resSeason==season)&&(resEp==0||resEp==episode),"Episode mismatch.");
        }
        var link=new Uri(new Uri(newTvRoot),S(result,"video_link"));
        Check(AllowedStreamUri(link)&&link.AbsolutePath.EndsWith(".m3u8",StringComparison.OrdinalIgnoreCase),"No valid HLS source was issued.");
        string refRaw=S(result,"referer");
        Uri refUri;
        if(String.IsNullOrEmpty(refRaw)||!Uri.TryCreate(refRaw,UriKind.Absolute,out refUri)||refUri.Scheme!="https"||refUri.Port!=443||!AllowedRefererHost(refUri.Host))
            refUri=new Uri("https://net89.cc/");
        string newTvBody=await FetchProviderManifest(link,refUri.AbsoluteUri,newTvUA,null);
        Check(newTvBody!=null,"Playback service is busy (waiting video returned). Please retry shortly.");
        string fallbackProxied=EnsureStreamProxy(refUri.AbsoluteUri,link.AbsoluteUri,newTvUA,null);
        LogEvent("Resolved fallback newtv "+provider+":"+id+" season="+season+" ep="+episode+" host="+link.Host);
        return new {url=fallbackProxied};
    }
}
