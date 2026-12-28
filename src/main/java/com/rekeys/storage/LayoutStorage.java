package com.rekeys.storage;
import com.google.gson.Gson; import com.google.gson.GsonBuilder; import com.rekeys.layout.KeyLayout; import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*;
public final class LayoutStorage {
 private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create(); private final Path root=FabricLoader.getInstance().getConfigDir().resolve("rekeys"); private final Path dir=root.resolve("layouts");
 public LayoutStorage() throws IOException { Files.createDirectories(dir); Files.createDirectories(root.resolve("backups")); }
 public List<KeyLayout> loadAll() throws IOException { List<KeyLayout> out=new ArrayList<>(); try(DirectoryStream<Path> s=Files.newDirectoryStream(dir,"*.json")){ for(Path p:s) try { KeyLayout l=GSON.fromJson(Files.readString(p),KeyLayout.class); if(l!=null&&l.id!=null&&l.bindings!=null)out.add(l); } catch(RuntimeException ignored){} } return out; }
 public void save(KeyLayout l)throws IOException { l.updatedAt=System.currentTimeMillis(); atomic(dir.resolve(clean(l.name)+"-"+l.id.substring(0,8)+".json"),GSON.toJson(l)); }
 public void delete(KeyLayout l)throws IOException { try(DirectoryStream<Path>s=Files.newDirectoryStream(dir,"*-"+l.id.substring(0,8)+".json")){for(Path p:s)Files.deleteIfExists(p);} }
 public void backup(String label,String json)throws IOException { atomic(root.resolve("backups").resolve(System.currentTimeMillis()+"-"+clean(label)+".json"),json); }
 public void saveConfig(String json)throws IOException { atomic(root.resolve("config.json"),json); }
 private void atomic(Path p,String v)throws IOException { Path t=p.resolveSibling(p.getFileName()+".tmp"); Files.writeString(t,v,StandardCharsets.UTF_8); try{Files.move(t,p,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(t,p,StandardCopyOption.REPLACE_EXISTING);} }
 private static String clean(String s){String v=s==null?"layout":s.replaceAll("[^a-zA-Z0-9._-]","_");return v.isBlank()?"layout":v.substring(0,Math.min(48,v.length()));}
}
