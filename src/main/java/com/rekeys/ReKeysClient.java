package com.rekeys;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.rekeys.config.ReKeysConfig;
import com.rekeys.gui.ReKeysScreen;
import com.rekeys.keybind.BindingManager;
import com.rekeys.layout.KeyLayout;
import com.rekeys.sharing.ShareCode;
import com.rekeys.storage.LayoutStorage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
public final class ReKeysClient implements ClientModInitializer {
 public static ReKeysClient INSTANCE;
 private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
 public LayoutStorage storage;
 public final List<KeyLayout> layouts=new ArrayList<>();
 public final ReKeysConfig config=new ReKeysConfig();
 @Override public void onInitializeClient(){
  INSTANCE=this;
  try{storage=new LayoutStorage();layouts.addAll(storage.loadAll());}
  catch(IOException e){System.err.println("[ReKeys] Storage error: "+e.getMessage());}
  ClientTickEvents.END_CLIENT_TICK.register(client->{if(client.options!=null&&client.options.inventoryKey.wasPressed()&&client.player!=null&&client.player.isSneaking()){} });
 }
 public void openScreen(){MinecraftClient.getInstance().setScreen(new ReKeysScreen());}
 public KeyLayout find(String id){return layouts.stream().filter(l->l.id.equals(id)).findFirst().orElse(null);}
 public void saveLayout(KeyLayout l){try{storage.save(l);if(!layouts.contains(l))layouts.add(l);}catch(IOException e){notify("ReKeys: save failed: "+e.getMessage());}}
 public void activate(String id){KeyLayout l=find(id);if(l==null)return;if(!config.activeLayoutId.isBlank())config.previousLayoutId=config.activeLayoutId;int count=BindingManager.apply(l);config.activeLayoutId=l.id;persist();notify("ReKeys: "+l.name+" activated ("+count+" keys)");}
 public void restorePrevious(){if(!config.previousLayoutId.isBlank())activate(config.previousLayoutId);}
 public void importCode(String code){try{KeyLayout l=ShareCode.decode(code);if(!config.activeLayoutId.isBlank())storage.backup("before-import",GSON.toJson(BindingManager.capture("Pre-import backup")));if(layouts.stream().anyMatch(x->x.name.equalsIgnoreCase(l.name)))l.name+=" (Imported)";saveLayout(l);activate(l.id);}catch(Exception e){notify("ReKeys import failed: "+e.getMessage());}}
 public String exportCode(KeyLayout l){try{return ShareCode.encode(l);}catch(IOException e){notify("ReKeys export failed.");return "";}}
 private void persist(){try{storage.saveConfig(GSON.toJson(config));}catch(IOException ignored){}}
 private void notify(String s){MinecraftClient c=MinecraftClient.getInstance();if(c.player!=null)c.player.sendMessage(Text.literal(s),true);}
}
