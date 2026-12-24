using System;
using System.IO;
using System.Drawing;
using System.Diagnostics;
using System.Windows.Forms;
using System.Linq;
using System.Net.Http;
using System.Text;
using System.Threading.Tasks;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

partial class Desktop : Form {
    WebView2 view = new WebView2();
    bool full;
    FormWindowState previous;
    string home = new Uri(Path.Combine(Application.StartupPath,"web","index.html")).AbsoluteUri;
#if TEST
    bool test = true;
#else
    bool test = false;
#endif
    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern bool SetProcessDPIAware();
    [STAThread] static void Main() {
        SetProcessDPIAware();
        Application.EnableVisualStyles();
        Application.Run(new Desktop());
    }
    Desktop() {
        Text="Netflix Pro";
        Icon=Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        BackColor=view.DefaultBackgroundColor=Color.FromArgb(12,12,14);
        MinimumSize=new Size(820,560);
        ClientSize=new Size(1280,760);
        StartPosition=FormStartPosition.CenterScreen;
        view.Dock=DockStyle.Fill;
        Controls.Add(view);
        if(test) { ShowInTaskbar=false; Opacity=0; }
        Shown+=Start;
        FormClosing+=(s,e)=>{StopStreamProxy();if(lease!=null){var t=ReleaseOnClose();t.Wait(1500);}};
    }
    void Full(bool on) {
        if(full==on)return;
        full=on;
        if(on)previous=WindowState;
        WindowState=FormWindowState.Normal;
        FormBorderStyle=on?FormBorderStyle.None:FormBorderStyle.Sizable;
        WindowState=on?FormWindowState.Maximized:previous;
    }
    async void Start(object sender,EventArgs args) {
        try {
            string profile=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"NetflixProDesktop",test?"Test":"Profile");
            await view.EnsureCoreWebView2Async(await CoreWebView2Environment.CreateAsync(null,profile));
            var core=view.CoreWebView2;
            core.Settings.AreDefaultContextMenusEnabled=false;
            core.Settings.AreBrowserAcceleratorKeysEnabled=false;
            core.Settings.IsZoomControlEnabled=false;
            core.NavigationStarting+=(s,e)=>{e.Cancel=e.Uri!=home;};
            core.NewWindowRequested+=(s,e)=>{e.Handled=true;};
            core.ContainsFullScreenElementChanged+=(s,e)=>Full(core.ContainsFullScreenElement);
            var json = new JavaScriptSerializer();
            core.Settings.IsPasswordAutosaveEnabled=false;
            core.WebMessageReceived+=async(s,e)=>{
                if(e.Source!=home)return;
                string msg=e.TryGetWebMessageAsString();
                try {
                if(msg=="subtitles")using(var d=new OpenFileDialog{Filter="Subtitles|*.srt;*.vtt"}) {
                    if(d.ShowDialog(this)==DialogResult.OK && new FileInfo(d.FileName).Length<900000)
                        core.PostWebMessageAsJson(json.Serialize(new {type="subtitle",text=File.ReadAllText(d.FileName),name=Path.GetFileName(d.FileName)}));
                }
                if(msg.StartsWith("rpc:")){await Rpc(msg.Substring(4));return;}
                if(msg=="signout"){SignOut();return;}
                if(!test && msg.StartsWith("auth:"))await Login(msg.Substring(5));
                if(msg=="fullscreen")Full(!full);
                if(msg=="exit")Full(false);
                if(Regex.IsMatch(msg,@"\Anetflix:[0-9]{5,12}\z"))
                    Process.Start(new ProcessStartInfo("https://www.netflix.com/title/"+msg.Substring(8)){UseShellExecute=true});
                if(msg=="files")using(var dialog=new OpenFileDialog{Multiselect=true,Filter="Videos|*.mp4;*.webm;*.m4v;*.mov;*.mkv",Title="Add videos to Netflix Pro"}) {
                    if(dialog.ShowDialog(this)==DialogResult.OK)
                        core.PostWebMessageAsJson(new JavaScriptSerializer().Serialize(dialog.FileNames.Select(f=>new {title=Path.GetFileNameWithoutExtension(f),url=new Uri(f).AbsoluteUri})));
                }
                }catch(Exception){
                    if(!IsDisposed)core.PostWebMessageAsJson(json.Serialize(new {type=msg.StartsWith("auth:")?"auth":"error",error=msg.StartsWith("auth:")?"Sign-in failed. Check your account, network and Firebase configuration.":"Could not load this resource."}));
                }
            };
#if TEST
            if(test) {
                await core.AddScriptToExecuteOnDocumentCreatedAsync("window.__testMode=true;");
                var streamDir=Environment.GetEnvironmentVariable("NETFLIXPRO_TEST_STREAM");
                if(String.IsNullOrEmpty(streamDir))streamDir=Path.GetFullPath(Path.Combine(Application.StartupPath,@"..\..\stream"));
                if(Directory.Exists(streamDir))
                    core.SetVirtualHostNameToFolderMapping("hls.test",streamDir,CoreWebView2HostResourceAccessKind.Allow);
            }
            if(test) core.NavigationCompleted+=async(s,e)=>{
                await Task.Delay(1750);
                using(var f=File.Create("preview.png"))await core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png,f);
                File.WriteAllText("result.json","["+await core.ExecuteScriptAsync(File.ReadAllText("test.js"))+",");
                foreach(var screen in new[]{"Browse","Explore","Search","Profiles","Setup","Details","Edit","Auth","Home"}){
                    await core.ExecuteScriptAsync("$('#toast').hidden=true;"+(screen=="Setup"?"setup()":screen=="Details"?"details(catalog[5])":screen=="Edit"?"edit(profile)":"go('"+screen+"',false)"));
                    await Task.Delay(screen=="Details"?900:200);
                    using(var f=File.Create(screen+".png"))await core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png,f);
                }
                await core.ExecuteScriptAsync("menu(true)");
                await Task.Delay(200);
                using(var f=File.Create("menu-person.png"))await core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png,f);
                await core.ExecuteScriptAsync("layer.replaceChildren()");
                await core.ExecuteScriptAsync(File.ReadAllText("record.js"));
                await System.Threading.Tasks.Task.Delay(100);
                string raw=await core.ExecuteScriptAsync("clip");
                File.WriteAllBytes("clip.webm",Convert.FromBase64String(raw.Trim('"')));
                await core.ExecuteScriptAsync("delete historyMap.test; video.muted=true;play({id:'test',title:'Playback test',url:"+new JavaScriptSerializer().Serialize(new Uri(Path.GetFullPath("clip.webm")).AbsoluteUri)+"})");
                await System.Threading.Tasks.Task.Delay(900);
                using(var f=File.Create("player.png"))await core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png,f);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({at:video.currentTime,error:video.error?.code,ready:video.readyState,progress:historyMap.test})")+",");
                await core.ExecuteScriptAsync("video.pause();seek(1);options(true)");
                await Task.Delay(200);
                using(var f=File.Create("player-subs.png"))await core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png,f);
                await core.ExecuteScriptAsync("dismiss();scenes()");
                await Task.Delay(800);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({at:video.currentTime,frames:document.querySelectorAll('.sceneBox canvas').length,sampled:sceneVideo?.currentTime})")+",");
                await core.ExecuteScriptAsync(@"dismiss();options(false);dismiss();subtitles('1\n00:00:00,000 --> 00:00:03,000\nTest','sample');");
                await Task.Delay(200);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({cues:video.textTracks[0]?.cues?.length, errors:faults})")+",");
                await core.ExecuteScriptAsync("const testVideo=playing;stopPlayer();play(testVideo)");
                await Task.Delay(350);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({resumed:video.currentTime})")+",");
                await core.ExecuteScriptAsync("nextFile={...playing,id:'second',title:'Episode 2'};delete historyMap.second;video.currentTime=3.94;");
                await Task.Delay(500);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({next:playing.id,errors:faults})")+",");
                // Test live HLS.js playback, seeking, and clean teardown via silent.m3u8
                await core.ExecuteScriptAsync("stopPlayer();delete historyMap.hlsTest;video.muted=true;play({id:'hlsTest',title:'HLS test',url:'https://hls.test/silent.m3u8',cloud:true})");
                await Task.Delay(1200);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({hlsLoaded:!!hlsInstance,hlsAt:video.currentTime,hlsReady:video.readyState,hlsError:video.error?.code,hlsDuration:video.duration})") + ",");
                await core.ExecuteScriptAsync("seek(3)");
                await Task.Delay(800);
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("({hlsSeekAt:video.currentTime,hlsFaults:faults})")+",");
                await core.ExecuteScriptAsync("stopPlayer()");
                // Test live TMDB catalog RPC (read-only) + identity lookup RPC + live Resolve() validation & proxy
                await core.ExecuteScriptAsync("window._rpcCheck={};Promise.all([rpc('catalog',{path:'trending/all/week'}).then(r=>window._rpcCheck.tmdb=(r.results||[]).length).catch(e=>window._rpcCheck.tmdbErr=e.message),rpc('identity',{type:'movie',tmdb:'550'}).then(r=>window._rpcCheck.idCount=(r.candidates||[]).length).catch(e=>window._rpcCheck.idErr=e.message)])");
                await Task.Delay(2500);
                string resolveErr=null;
                try {
                    var mres=json.Deserialize<System.Collections.Generic.Dictionary<string,object>>(json.Serialize(await Resolve(new System.Collections.Generic.Dictionary<string,object>{{"provider","nf"},{"content","80185760"},{"title","Blade Runner 2049"},{"year","2017"},{"season",0},{"episode",0}})));
                    string proxyUrl=S(mres,"url");
                    using(var pr=await api.GetAsync(proxyUrl)){
                        string m3u8=await pr.Content.ReadAsStringAsync();
                        bool noWait=!IsWaitingVideo(m3u8);
                        var line=m3u8.Split('\n').Select(l=>l.Trim()).FirstOrDefault(l=>l.StartsWith("http://127.0.0.1:")&&!l.Contains("subs"));
                        bool subOk=false;
                        if(line!=null){
                            using(var sr=await api.GetAsync(line)){
                                string sub=await sr.Content.ReadAsStringAsync();
                                subOk=sr.IsSuccessStatusCode&&sub.StartsWith("#EXTM3U")&&!IsWaitingVideo(sub);
                            }
                        }
                        await core.ExecuteScriptAsync("window._rpcCheck.resolveOk="+(pr.IsSuccessStatusCode&&m3u8.Contains("#EXTM3U")&&noWait&&subOk?"true":"false")+";window._rpcCheck.noWaitingVideo="+(noWait?"true":"false")+";window._rpcCheck.subProxyOk="+(subOk?"true":"false"));
                    }
                    var tvres=json.Deserialize<System.Collections.Generic.Dictionary<string,object>>(json.Serialize(await Resolve(new System.Collections.Generic.Dictionary<string,object>{{"provider","nf"},{"content","70143836"},{"title","Breaking Bad"},{"year","2008"},{"season",1},{"episode",1}})));
                    using(var tpr=await api.GetAsync(S(tvres,"url"))){
                        string tm3u8=await tpr.Content.ReadAsStringAsync();
                        await core.ExecuteScriptAsync("window._rpcCheck.tvResolveOk="+(tpr.IsSuccessStatusCode&&tm3u8.Contains("#EXTM3U")&&!IsWaitingVideo(tm3u8)?"true":"false"));
                    }
                    var stres=json.Deserialize<System.Collections.Generic.Dictionary<string,object>>(json.Serialize(await Resolve(new System.Collections.Generic.Dictionary<string,object>{{"provider","nf"},{"content","80057281"},{"title","Stranger Things"},{"year","2016"},{"season",1},{"episode",1}})));
                    using(var spr=await api.GetAsync(S(stres,"url"))){
                        string sm3u8=await spr.Content.ReadAsStringAsync();
                        await core.ExecuteScriptAsync("window._rpcCheck.strangerOk="+(spr.IsSuccessStatusCode&&sm3u8.Contains("#EXTM3U")&&!IsWaitingVideo(sm3u8)?"true":"false"));
                    }
                    // Verify Beast Games using the catalog's single-season PV ID (must auto-resolve parent show -> S01E01)
                    var bgres=json.Deserialize<System.Collections.Generic.Dictionary<string,object>>(json.Serialize(await Resolve(new System.Collections.Generic.Dictionary<string,object>{{"provider","pv"},{"content","0P3CYGEBRJPVPXCBTT883N9SV8"},{"title","Beast Games"},{"year","2024"},{"season",1},{"episode",1}})));
                    using(var bpr=await api.GetAsync(S(bgres,"url"))){
                        string bm3u8=await bpr.Content.ReadAsStringAsync();
                        await core.ExecuteScriptAsync("window._rpcCheck.beastGamesOk="+(bpr.IsSuccessStatusCode&&bm3u8.Contains("#EXTM3U")&&!IsWaitingVideo(bm3u8)?"true":"false"));
                    }
                } catch(Exception ex) {
                    resolveErr=ex.Message;
                }
                if(resolveErr!=null)await core.ExecuteScriptAsync("window._rpcCheck.resolveErr="+json.Serialize(resolveErr));
                File.AppendAllText("result.json",await core.ExecuteScriptAsync("window._rpcCheck")+"]");
                Close();
            };
#endif
            core.Navigate(home);
            view.Focus();
        } catch(Exception ex) {
            if(test)File.WriteAllText("result.json",ex.ToString());
            else MessageBox.Show(ex.Message,Text);
            Close();
        }
    }
}



