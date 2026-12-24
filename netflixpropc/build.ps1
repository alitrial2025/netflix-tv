param([string]$Repo=(Split-Path $PSScriptRoot),[string]$Sdk="$PSScriptRoot\sdk",[switch]$TestBuild,[string]$Hls="$PSScriptRoot\sdk-hls")
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if(!(Test-Path "$Sdk\lib\net462\Microsoft.Web.WebView2.Core.dll")){
    Invoke-WebRequest https://api.nuget.org/v3-flatcontainer/microsoft.web.webview2/1.0.2903.40/microsoft.web.webview2.1.0.2903.40.nupkg -OutFile sdk.zip
    if((Get-FileHash sdk.zip).Hash -ne 'EF128016DD1E51C59178C827ED5B8AA3322C57AFA8675D930F8109505542AD74'){throw 'SDK hash mismatch'}
    Expand-Archive sdk.zip $Sdk -Force
}
New-Item -ItemType Directory bin\web\art -Force | Out-Null
Copy-Item web\* bin\web -Force
if(!(Test-Path "$Hls\dist\hls.min.js")){
    New-Item -ItemType Directory $Hls -Force | Out-Null
    Invoke-WebRequest https://registry.npmjs.org/hls.js/-/hls.js-1.6.13.tgz -OutFile "$Hls\hls.tgz"
    if((Get-FileHash "$Hls\hls.tgz" -Algorithm SHA512).Hash -ne '84D1338D93477F96C5AD436F752E3FD518C86A7B89EACCE958D7D3697E48E967C6CA7597193ECAFD840B62D7A64AF144C7378C760744E12B3254B25B7793DC64'){throw 'hls.js archive checksum mismatch'}
    tar -xf "$Hls\hls.tgz" -C $Hls --strip-components 1 package/dist/hls.min.js package/LICENSE
}
if((Get-FileHash "$Hls\dist\hls.min.js").Hash -ne '7C47CD97D7A6E7B98D9623DD8ED9A6D45AF4BE4085E0C2001CD7175C2B4CFB07'){throw 'hls.js checksum mismatch'}
Copy-Item "$Hls\dist\hls.min.js" bin\web
Copy-Item "$Hls\LICENSE" bin\hls-LICENSE.txt
Copy-Item "$Repo\advertising-video\assets\*.jpg" bin\web\art
Copy-Item "$Repo\assets\branding\netflixpro.svg","$Repo\assets\branding\npro.svg","$Repo\app\src\main\assets\kids_characters\*.png" bin\web\art
$data=Get-Content "$Repo\advertising-video\catalogue.json" -Raw -Encoding UTF8
Set-Content bin\web\catalog.js "const catalog=$data;" -Encoding UTF8
foreach($lib in 'Core','WinForms'){Copy-Item "$Sdk\lib\net462\Microsoft.Web.WebView2.$lib.dll" bin}
Copy-Item "$Sdk\runtimes\win-x64\native\WebView2Loader.dll" bin
Copy-Item "$Sdk\LICENSE.txt","$Sdk\NOTICE.txt" bin
Add-Type -AssemblyName System.Drawing
$b=[Drawing.Bitmap]::new(64,64)
$g=[Drawing.Graphics]::FromImage($b)
$g.Clear([Drawing.Color]::Black)
$g.DrawString('N',[Drawing.Font]::new('Arial',40,[Drawing.FontStyle]::Bold),[Drawing.Brushes]::Red,3,-1)
$f=[IO.File]::Create("$PSScriptRoot\app.ico")
[Drawing.Icon]::FromHandle($b.GetHicon()).Save($f)
$f.Dispose()
$g.Dispose()
$b.Dispose()
$mode=if($TestBuild){'/define:TEST'}else{'/optimize+'}
& "$env:windir\Microsoft.NET\Framework64\v4.0.30319\csc.exe" $mode /nologo /target:winexe /platform:x64 /win32icon:app.ico /out:bin\NetflixPro.exe /r:System.Net.Http.dll /r:System.Security.dll /r:System.Web.Extensions.dll /r:bin\Microsoft.Web.WebView2.Core.dll /r:bin\Microsoft.Web.WebView2.WinForms.dll App.cs Online.cs
if($LASTEXITCODE){throw 'Build failed'}



