# GeckoView ships its own consumer rules; keep our Tile service entry point
# (instantiated by the system via the manifest) and FileProvider.
-keep class com.kuo.wearbrowser.BrowserTileService { *; }
-keep class androidx.core.content.FileProvider { *; }
# R8 full-mode optimisations that are safe for this app.
-allowaccessmodification
-repackageclasses
