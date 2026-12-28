package com.rekeys.gui;
import com.rekeys.ReKeysClient;
import com.rekeys.keybind.BindingManager;
import com.rekeys.layout.KeyLayout;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
public final class ReKeysScreen extends Screen {
 private final ReKeysClient app=ReKeysClient.INSTANCE;
 private int selected=0;
 private TextFieldWidget name,code;
 private String status="Select a profile or save your current controls.";
 public ReKeysScreen(){super(Text.literal("ReKeys"));}
 @Override protected void init(){
  int x=width/2-150;
  name=new TextFieldWidget(textRenderer,x,43,300,20,Text.literal("Layout name"));name.setPlaceholder(Text.literal("Layout name"));addDrawableChild(name);
  code=new TextFieldWidget(textRenderer,x,height-51,300,20,Text.literal("Share code"));code.setPlaceholder(Text.literal("Paste share code"));addDrawableChild(code);
  addDrawableChild(ButtonWidget.builder(Text.literal("Save Current"),b->{String n=name.getText().isBlank()?"Layout "+(app.layouts.size()+1):name.getText();KeyLayout l=new KeyLayout();l.name=n;l.bindings=BindingManager.capture(n).bindings;app.saveLayout(l);status="Saved "+n;}).dimensions(x,70,145,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Apply Selected"),b->{KeyLayout l=selected();if(l!=null){app.activate(l.id);status="Applied "+l.name;}}).dimensions(x+155,70,145,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Duplicate"),b->{KeyLayout l=selected();if(l!=null){app.saveLayout(l.copy(l.name+" Copy"));status="Duplicated";}}).dimensions(x,96,95,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Delete"),b->{KeyLayout l=selected();if(l!=null)try{app.storage.delete(l);app.layouts.remove(l);selected=0;status="Deleted";}catch(Exception e){status=e.getMessage();}}).dimensions(x+102,96,95,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Export"),b->{KeyLayout l=selected();if(l!=null){code.setText(app.exportCode(l));status="Code generated; copy it from the field.";}}).dimensions(x+205,96,95,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Import & Apply"),b->{app.importCode(code.getText().trim());status="Import processed; check chat for errors.";}).dimensions(x,height-26,145,20).build());
  addDrawableChild(ButtonWidget.builder(Text.literal("Restore Previous"),b->{app.restorePrevious();status="Restore requested.";}).dimensions(x+155,height-26,145,20).build());
 }
 private KeyLayout selected(){return app.layouts.isEmpty()?null:app.layouts.get(Math.max(0,Math.min(selected,app.layouts.size()-1)));}
 @Override public void render(DrawContext c,int mx,int my,float d){
  renderBackground(c,mx,my,d);c.fill(width/2-170,12,width/2+170,height-12,0xE91A1724);
  c.drawCenteredTextWithShadow(textRenderer,"ReKeys",width/2,18,0xFFD5A5FF);
  KeyLayout active=app.find(app.config.activeLayoutId);c.drawCenteredTextWithShadow(textRenderer,"Active: "+(active==null?"None":active.name),width/2,30,0xFFCDB8E8);
  super.render(c,mx,my,d);int y=126;
  for(int i=0;i<app.layouts.size()&&i<8;i++){KeyLayout l=app.layouts.get(i);c.drawTextWithShadow(textRenderer,(i==selected?"> ":"  ")+l.name,width/2-145,y,i==selected?0xFFD5A5FF:0xFFE8E2EE);c.drawTextWithShadow(textRenderer,l.bindings.size()+" bindings",width/2+70,y,0xFFB8AFC2);y+=19;}
  c.drawCenteredTextWithShadow(textRenderer,status,width/2,height-72,0xFFE0C8FF);
 }
 @Override public boolean mouseClicked(double mx,double my,int button){int i=((int)my-126)/19;if(mx>=width/2-150&&my>=126&&i>=0&&i<app.layouts.size()&&i<8){selected=i;name.setText(app.layouts.get(i).name);return true;}return super.mouseClicked(mx,my,button);}
 @Override public boolean shouldPause(){return false;}
}
