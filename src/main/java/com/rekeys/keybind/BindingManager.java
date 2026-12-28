package com.rekeys.keybind;
import com.rekeys.layout.KeyLayout; import com.rekeys.mixin.KeyBindingAccessor; import net.minecraft.client.option.KeyBinding; import net.minecraft.client.util.InputUtil; import java.util.*;
public final class BindingManager { private BindingManager(){}
 public static KeyLayout capture(String name){KeyLayout l=new KeyLayout();l.name=name;for(var e:KeyBindingAccessor.rekeys$getKeysById().entrySet())l.bindings.put(e.getKey(),e.getValue().getBoundKey().getTranslationKey());return l;}
 public static int apply(KeyLayout l){Map<String,KeyBinding> all=KeyBindingAccessor.rekeys$getKeysById();int n=0;for(var e:l.bindings.entrySet()){KeyBinding k=all.get(e.getKey());if(k!=null)try{k.setBoundKey(InputUtil.fromTranslationKey(e.getValue()));n++;}catch(RuntimeException ignored){}}KeyBinding.updateKeysByCode();KeyBinding.unpressAll();return n;}
 public static Map<String,String> conflicts(KeyLayout l){Map<String,String> seen=new HashMap<>(),out=new LinkedHashMap<>();for(var e:l.bindings.entrySet()){String key=e.getValue();if(key==null||key.endsWith(".unbound"))continue;String old=seen.putIfAbsent(key,e.getKey());if(old!=null)out.put(e.getKey(),old);}return out;}
}
