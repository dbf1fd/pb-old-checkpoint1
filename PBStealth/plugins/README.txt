Put plugin DLLs here. Each DLL must contain a class implementing
PBStealth.Api.IPlugin and reference PBStealth.exe.

Compile a plugin against the built exe:

  csc /target:library /out:plugins\MyPlugin.dll /r:bin\Release\net8.0-windows\PBStealth.dll MyPlugin.cs

See ..\README.md for the API surface.
