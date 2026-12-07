package com.mike.habitrainskins.workbench;

import com.google.gson.*;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.api.skin.client.SkinPreviewContext;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mike.habitrainskins.client.claw.ClawRenderer;
import com.mike.habitrainskins.client.knife.*;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mike.habitrainskins.client.usp.*;
import com.mike.habitrainskins.client.wand.WandWorkbenchBridge;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import java.nio.file.*;
import java.util.*;

public final class WorkbenchScreen extends Screen {
    private static final int TEXT = 0xFFDAE4EF, MUTED = 0xFF8798AD, ACCENT = 0xFF62DBC3;
    private static final String[] VIEWS = {"模型", "人物", "第一人称", "世界第三人称"};
    private final SkinPreviewContext.Session preview = new SkinPreviewContext.Session();
    private EditBox search, fieldSearch, value;
    private int leftWidth, rightWidth, listPage, fieldPage, assetIndex, fieldIndex = -1;
    public int view, background, light;
    public float yaw = 35, pitch = -15, zoom = 1, fov = 70;
    private final List<String> assetPaths = new ArrayList<>();
    private JsonObject document;
    private String loadedAsset = "";
    private List<AssetWorkspace.Leaf> leaves = List.of();
    private int seenRevision;
    private String error = "";
    private Button play, viewButton, hand, speed, auto;
    private int pendingShot;
    private ExportJob export;
    private RenderTarget sceneCopy;
    private static final class ExportJob {
        Path folder; JsonObject settings; JsonArray frames = new JsonArray();
        int frame, wait, count, savedSkin; boolean all, savedPlaying;
        float savedTime; JsonObject savedSettings;
    }
    public WorkbenchScreen() { super(Component.literal("皮肤开发工作台")); }
    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x,y,w,20).build());
    }
    private Button control(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x,y,w,20).build());
    }
    @Override protected void init() {
        leftWidth = Math.max(110, Math.min(154, width / 4)); rightWidth = Math.max(160, Math.min(206, width / 3));
        int r = width - rightWidth + 8, rw = rightWidth - 16;
        search = new EditBox(font, 8, 43, leftWidth-16, 18, Component.literal("搜索皮肤"));
        search.setMaxLength(100); search.setResponder(s -> listPage = 0); addRenderableWidget(search);
        search.setHint(Component.literal("搜索皮肤名称或 ID"));
        button("上一页", 8, height-58, (leftWidth-20)/2, () -> listPage = Math.max(0, listPage-1));
        button("下一页", 12+(leftWidth-20)/2, height-58, (leftWidth-20)/2, () -> listPage++);
        viewButton = control("视图: " + VIEWS[view], r, 43, rw, () -> applyView((view+1)%VIEWS.length));
        hand = control(Workbench.left ? "左手" : "右手", r, 67, (rw-4)/2, () -> { Workbench.left=!Workbench.left; Workbench.equip(); });
        button("副手:切换", r+(rw+4)/2,67,(rw-4)/2,() -> { Workbench.offhand=!Workbench.offhand; Workbench.equip(); });
        button("输入序列",r,91,(rw-4)/2,() -> { Workbench.motion.rawClip=""; Workbench.motion.action=(Workbench.motion.action+1)%PreviewMotion.ACTIONS.size(); Workbench.motion.seek(0); });
        button("单段动画",r+(rw+4)/2,91,(rw-4)/2,this::cycleClip);
        speed = control("速度",r,115,(rw-4)/2,() -> { float s=Workbench.motion.speed; Workbench.motion.speed=s==1?.25f:s==.25f?.5f:s==.5f?2:1; });
        button("循环:切换",r+(rw+4)/2,115,(rw-4)/2,() -> Workbench.motion.loop=!Workbench.motion.loop);
        button("背景",r,139,(rw-4)/2,() -> background=(background+1)%3);
        button("光照",r+(rw+4)/2,139,(rw-4)/2,() -> light=(light+1)%3);
        auto = control("自动重载",r,163,(rw-4)/2,() -> Workbench.autoReload=!Workbench.autoReload);
        button("立即重载",r+(rw+4)/2,163,(rw-4)/2,() -> Workbench.reload(true));
        button("资源 ◀",r,195,(rw-4)/2,() -> asset(-1));
        button("资源 ▶",r+(rw+4)/2,195,(rw-4)/2,() -> asset(1));
        fieldSearch = new EditBox(font,r,221,rw,18,Component.literal("筛选字段 / 例如 rotation"));
        fieldSearch.setMaxLength(160); fieldSearch.setResponder(s -> fieldPage=0); addRenderableWidget(fieldSearch);
        fieldSearch.setHint(Component.literal("筛选字段 · 如 rotation"));
        int bottom = height-103;
        button("字段 ◀",r,bottom,(rw-4)/2,() -> fieldPage=Math.max(0,fieldPage-1));
        button("字段 ▶",r+(rw+4)/2,bottom,(rw-4)/2,() -> fieldPage++);
        value = new EditBox(font,r,bottom+24,rw,18,Component.literal("字段值 (JSON)"));
        value.setMaxLength(4096); addRenderableWidget(value);
        value.setHint(Component.literal("选择字段后编辑 JSON 值"));
        button("保存",r,bottom+46,(rw-4)/2,this::saveField);
        button("撤销",r+(rw+4)/2,bottom+46,(rw-4)/2,() -> { try { if (Workbench.assets.undo()) { loadAsset(); Workbench.reload(true); } } catch(Exception e) { error=e.getMessage(); } });
        button("生成可编辑动作",r,bottom+70,rw,() -> {
            try { MotionAuthoring.initialize(Workbench.skin().id()); selectionChanged(); } catch(Exception e) { error=e.getMessage(); }
        });
        int c = leftWidth+10, cw = width-leftWidth-rightWidth-20;
        play = control("暂停",c,height-57,Math.max(40,cw/4-3),() -> Workbench.motion.playing=!Workbench.motion.playing);
        button("截图",c+cw/4,height-57,Math.max(40,cw/4-3),this::capture);
        button("序列",c+cw/2,height-57,Math.max(40,cw/4-3),() -> startExport(false));
        button("全皮肤",c+3*cw/4,height-57,Math.max(40,cw/4-3),() -> startExport(true));
        button("保存会话",width-158,8,74,Workbench::saveSession);
        button("时长 -1秒",width-346,8,88,() -> Workbench.motion.duration=Math.max(.1f,Workbench.motion.duration-1));
        button("时长 +1秒",width-252,8,88,() -> Workbench.motion.duration=Math.min(60,Workbench.motion.duration+1));
        button("退出",width-78,8,70,() -> minecraft.stop());
        if (!Workbench.skins.isEmpty()) selectionChanged();
    }
    public void selectionChanged() {
        assetPaths.clear();
        var s = Workbench.skin();
        for (String candidate : List.of("geometry/"+s.id()+".json", "geometry/back/"+s.id()+".json",
                "models/"+s.model().getPath()+".json", "models/"+s.model().getPath()+"_in_hand.json",
                "motion/"+s.id()+".json")) {
            String path="assets/habitrain_skins/"+candidate;
            if (Files.isRegularFile(Workbench.assets.source.resolve(path))) assetPaths.add(path);
        }
        assetIndex=0; fieldPage=0; fieldIndex=-1; loadAsset();
        int visible=filteredSkins().indexOf(Workbench.selected);
        if(visible>=0) listPage=visible/Math.max(1,(height-133)/27);
    }
    private void asset(int delta) { if (!assetPaths.isEmpty()) { assetIndex=Math.floorMod(assetIndex+delta,assetPaths.size()); fieldPage=0; fieldIndex=-1; loadAsset(); } }
    public void loadAsset() {
        try {
            if (assetPaths.isEmpty()) { document=null; leaves=List.of(); loadedAsset=""; return; }
            loadedAsset=assetPaths.get(assetIndex); document=Workbench.assets.read(loadedAsset);
            leaves=AssetWorkspace.leaves(document); error="";
        } catch(Exception e) { error=e.getMessage(); document=null; leaves=List.of(); }
    }
    private List<Integer> filteredFields() {
        List<Integer> ids = new ArrayList<>(); String filter=fieldSearch==null?"":fieldSearch.getValue().toLowerCase(Locale.ROOT);
        for (int i=0;i<leaves.size();i++) if (leaves.get(i).pointer().toLowerCase(Locale.ROOT).contains(filter)) ids.add(i);
        return ids;
    }
    private List<Integer> filteredSkins() {
        List<Integer> ids=new ArrayList<>(); String filter=search==null?"":search.getValue().toLowerCase(Locale.ROOT);
        for(int i=0;i<Workbench.skins.size();i++) { var s=Workbench.skins.get(i); if((s.type()+"/"+s.id()+" "+skinName(i)).toLowerCase(Locale.ROOT).contains(filter)) ids.add(i); }
        return ids;
    }
    private String skinName(int i) { var s=Workbench.skins.get(i); return Component.translatable("skin.habitrain_lottery."+s.type()+"."+s.id()).getString(); }
    private void saveField() {
        if(document==null || fieldIndex<0) return;
        try {
            JsonObject next=document.deepCopy(); AssetWorkspace.replace(next,leaves.get(fieldIndex).pointer(),value.getValue());
            Workbench.assets.save(loadedAsset,next); loadAsset(); Workbench.reload(true);
        } catch(Exception e) { error=e.getMessage(); }
    }
    public void applyView(int next) {
        view=Math.floorMod(next,VIEWS.length); Workbench.scene=view>=2;
        if(view>0 && minecraft.player==null) Workbench.world();
        minecraft.options.setCameraType(view==3?CameraType.THIRD_PERSON_FRONT:CameraType.FIRST_PERSON);
        if (viewButton!=null) viewButton.setMessage(Component.literal("视图: "+VIEWS[view]));
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partial) { }
    @Override public void removed() {
        if(sceneCopy!=null) {sceneCopy.destroyBuffers();sceneCopy=null;}
    }
    @Override public void onClose() { Workbench.saveSession(); Workbench.scene=false; minecraft.options.hideGui=false; Workbench.freeWorld(); }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        Workbench.advance();
        if(Workbench.revision!=seenRevision) { seenRevision=Workbench.revision; loadAsset(); }
        int x1=leftWidth+5,x2=width-rightWidth-5,y1=43,y2=height-67;
        if(!Workbench.scene) {
            int color=background==0?0xFF111B28:background==1?0xFFEBE9E0:0xFF3A3448;
            g.fill(0,0,width,height,color);
            for(int x=x1;x<x2;x+=20) g.fill(x,y1,x+1,y2,background==1?0xFFD8D7CD:0xFF233043);
            for(int y=y1;y<y2;y+=20) g.fill(x1,y,x2,y+1,background==1?0xFFD8D7CD:0xFF233043);
        } else if(minecraft.player!=null) worldViewport(g,x1,y1,x2,y2);
        g.enableScissor(x1,y1,x2,y2);
        PreviewMotion.rendering=true;
        try {
            if(view==0) renderModel(g,(x1+x2)/2f,(y1+y2)/2f,Math.min(x2-x1,y2-y1)*.62f*zoom);
            else if(view==1 && minecraft.player!=null) renderPlayer(g,(x1+x2)/2f,y2-18,Math.min((y2-y1)/2.1f,(x2-x1)/1.2f)*zoom);
            else if(minecraft.player!=null) {
                minecraft.options.fov().set((int)fov);
                minecraft.player.setYRot(180+yaw); minecraft.player.yRotO=180+yaw;
                minecraft.player.setXRot(pitch); minecraft.player.xRotO=pitch;
            }
        } catch(Exception e) { error="预览失败: "+e.getMessage(); }
        finally { g.flush(); PreviewMotion.rendering=false; g.disableScissor(); }
        if(pendingShot>0 && !Workbench.reloading() && minecraft.getOverlay()==null && --pendingShot==0) writeShot(null);
        if(export!=null && !Workbench.reloading() && minecraft.getOverlay()==null && ++export.wait>=3) exportFrame();
        g.fill(0,0,width,36,0xFF0B1320); g.fill(0,36,leftWidth,height,0xFF182335);
        g.fill(width-rightWidth,36,width,height,0xFF182335); g.fill(leftWidth,height-64,width-rightWidth,height,0xFF0B1320);
        g.drawString(font,"HABI / 皮肤开发工作台",10,13,ACCENT,false);
        g.drawString(font,"资源",width-rightWidth+8,183,MUTED,false);
        int rows=Math.max(1,(height-133)/27); var ids=filteredSkins(); listPage=Math.min(listPage,Math.max(0,(ids.size()-1)/rows));
        for(int row=0;row<rows && listPage*rows+row<ids.size();row++) {
            int i=ids.get(listPage*rows+row), y=68+row*27; var s=Workbench.skins.get(i);
            if(i==Workbench.selected) g.fill(4,y-2,leftWidth-4,y+24,0xFF2B4855);
            g.drawString(font,fit(skinName(i),leftWidth-16),8,y,i==Workbench.selected?ACCENT:TEXT,false);
            g.drawString(font,fit(s.type()+"/"+s.id(),leftWidth-16),8,y+12,MUTED,false);
        }
        int fieldRows=Math.max(0,(height-350)/14); var fields=filteredFields();
        if(fieldRows>0) fieldPage=Math.min(fieldPage,Math.max(0,(fields.size()-1)/fieldRows));
        for(int row=0;row<fieldRows && fieldPage*fieldRows+row<fields.size();row++) {
            int i=fields.get(fieldPage*fieldRows+row),y=244+row*14;
            if(i==fieldIndex) g.fill(width-rightWidth+5,y-1,width-5,y+12,0xFF2B4855);
            g.drawString(font,fit(leaves.get(i).pointer()+" = "+leaves.get(i).value(),rightWidth-16),width-rightWidth+8,y,TEXT,false);
        }
        if(!loadedAsset.isEmpty()) g.drawString(font,fit(loadedAsset.substring("assets/habitrain_skins/".length()),width-leftWidth-rightWidth-24),leftWidth+12,47,MUTED,false);
        g.drawString(font,fit((Workbench.motion.rawClip.isEmpty()?PreviewMotion.ACTIONS.get(Workbench.motion.action):Workbench.motion.rawClip)+" · "+VIEWS[view]+(Workbench.offhand?" · 副手占用":""),x2-x1-14),x1+8,61,ACCENT,false);
        if(view>0 && minecraft.player==null) g.drawCenteredString(font,"正在准备本地场景…",(x1+x2)/2,(y1+y2)/2,TEXT);
        drawTimeline(g);
        play.setMessage(Component.literal(Workbench.motion.playing?"暂停":"播放")); hand.setMessage(Component.literal(Workbench.left?"左手":"右手"));
        speed.setMessage(Component.literal(Workbench.motion.speed+" 倍")); auto.setMessage(Component.literal(Workbench.autoReload?"自动:开":"自动:关"));
        super.render(g,mouseX,mouseY,partial);
        String footer=!error.isEmpty()?error:export!=null?"导出 "+export.frame+" / "+export.count:Workbench.status;
        g.drawString(font,fit(footer,width-16),8,height-13,error.isEmpty()?MUTED:0xFFFFAD82,false);
        if(width<570 || height<365) g.drawCenteredString(font,"窗口过小：请放大窗口或减小 GUI 缩放",width/2,30,0xFFFFAD82);
    }
    private String fit(String text,int pixels) { return font.plainSubstrByWidth(text,Math.max(0,pixels)); }
    /** Fit the complete real game frame into the editor, preserving its aspect and hand framing. */
    private void worldViewport(GuiGraphics g,int x1,int y1,int x2,int y2) {
        g.flush();
        RenderTarget main=minecraft.getMainRenderTarget();
        int read=GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),draw=GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            if(sceneCopy==null) sceneCopy=new TextureTarget(main.width,main.height,false,Minecraft.ON_OSX);
            else if(sceneCopy.width!=main.width || sceneCopy.height!=main.height) sceneCopy.resize(main.width,main.height,Minecraft.ON_OSX);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,main.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,sceneCopy.frameBufferId);
            GL30.glBlitFramebuffer(0,0,main.width,main.height,0,0,main.width,main.height,GL11.GL_COLOR_BUFFER_BIT,GL11.GL_NEAREST);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);
            g.fill(leftWidth,36,width-rightWidth,height-64,0xFF111B28);g.flush();
            float factor=Math.min((x2-x1)/(float)main.width,(y2-y1)/(float)main.height);
            float w=main.width*factor,h=main.height*factor,x=(x1+x2-w)/2f,y=(y1+y2-h)/2f;
            float sx=main.width/(float)width,sy=main.height/(float)height;
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,sceneCopy.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,main.frameBufferId);
            GL30.glBlitFramebuffer(0,0,main.width,main.height,Math.round(x*sx),Math.round(main.height-(y+h)*sy),
                    Math.round((x+w)*sx),Math.round(main.height-y*sy),GL11.GL_COLOR_BUFFER_BIT,GL11.GL_NEAREST);
        } finally {GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);}
    }
    private void drawTimeline(GuiGraphics g) {
        int x=leftWidth+10,w=width-leftWidth-rightWidth-20,y=height-80;
        g.fill(x,y,x+w,y+4,0xFF3F4F65); int marker=x+(int)(w*Workbench.motion.seconds/Workbench.motion.duration);
        g.fill(x,y,marker,y+4,ACCENT); g.fill(marker-1,y-3,marker+2,y+8,TEXT);
        g.drawString(font,String.format(Locale.ROOT,"%.2f / %.1f 秒 · %s",Workbench.motion.seconds,Workbench.motion.duration,Workbench.motion.loop?"循环":"单次"),x,height-30,MUTED,false);
    }
    private int packedLight() { return light==0?LightTexture.FULL_BRIGHT:light==1?LightTexture.pack(8,8):LightTexture.pack(3,0); }
    private void renderModel(GuiGraphics g,float x,float y,float scale) {
        var s=Workbench.skin(); var stack=SkinItems.styled(s.type(),s.id());
        var model=minecraft.getModelManager().getModel(s.model(true));
        PoseStack poses=g.pose(); poses.pushPose();
        try {
            poses.translate(x,y,180); poses.scale(scale,-scale,scale);
            poses.mulPose(Axis.XP.rotationDegrees(pitch)); poses.mulPose(Axis.YP.rotationDegrees(yaw));
            if(s.id().equals("emerald_claw")) ClawRenderer.renderPose(minecraft.getItemRenderer(),ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    Workbench.left,poses,g.bufferSource(),packedLight(),OverlayTexture.NO_OVERLAY,model,Workbench.motion.claw());
            else if(s.id().equals("astral_wand")) WandWorkbenchBridge.render(poses,g.bufferSource(),model,Workbench.left,Workbench.motion.wand(),Workbench.motion.seconds*20,packedLight());
            else if(s.id().equals("usp_s") || s.id().equals("deagle")) {
                var rig=UspPistolModels.rig(s.id().equals("deagle")?ImportedPistol.DEAGLE:ImportedPistol.USP_S);
                var frame=Workbench.motion.pistol();
                if(rig!=null) mesh(g,rig,rig.pose(frame.action(),frame.seconds(),"",0),rig.displayBasis(),s.type(),s.id());
            } else if(s.id().equals("ct_knife") || s.id().equals("t_knife")) {
                var rig=McsKnifeModels.rig(s.id()); if(rig!=null) mesh(g,rig.source(),rig.pose(Workbench.motion.knife()),rig.itemBasis(),s.type(),s.id());
            } else minecraft.getItemRenderer().render(stack,ItemDisplayContext.GUI,Workbench.left,poses,g.bufferSource(),packedLight(),OverlayTexture.NO_OVERLAY,model);
        } finally { poses.popPose(); }
    }
    private void mesh(GuiGraphics g,UspRig rig,Matrix4f[] bones,Matrix4f basis,String type,String id) {
        PoseStack poses=g.pose(); poses.pushPose();
        try {
            if(Workbench.left) poses.scale(-1,1,1);
            Vector3f min=new Vector3f(Float.POSITIVE_INFINITY),max=new Vector3f(Float.NEGATIVE_INFINITY);
            for(int i=0;i<rig.bones().size();i++) {
                var bone=rig.bones().get(i);if(!rig.visible(bone))continue;
                var matrix=new Matrix4f(basis).mul(bones[i]);
                for(var face:bone.faces())for(float[] vertex:face.vertices()) {
                    var p=matrix.transformPosition(new Vector3f(vertex[0],vertex[1],vertex[2]));min.min(p);max.max(p);
                }
            }
            if(!Float.isFinite(min.x))return;
            Vector3f center=new Vector3f(min).add(max).mul(.5f);
            float fit=16/Math.max(1,new Vector3f(max).sub(min).length());
            poses.scale(fit,fit,fit);poses.translate(-center.x/16,-center.y/16,-center.z/16);
            poses.scale(1/16f,1/16f,1/16f);
            poses.mulPose(basis);
            for(int i=0;i<rig.bones().size();i++) {
                var bone=rig.bones().get(i); if(!rig.visible(bone)) continue;
                Matrix4f matrix=new Matrix4f(poses.last().pose()).mul(bones[i]); Matrix3f normals=matrix.normal(new Matrix3f());
                String texture=id+(bone.material()==1 && id.equals("usp_s")?"_silencer":"");
                var out=g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("habitrain_skins","textures/item/skins/"+type+"/"+texture+".png")));
                for(var face:bone.faces()) { var normal=normals.transform(new Vector3f(face.normal())).normalize();
                    for(float[] vertex:face.vertices()) out.addVertex(matrix,vertex[0],vertex[1],vertex[2]).setColor(-1).setUv(vertex[3],vertex[4])
                            .setLight(packedLight()).setOverlay(OverlayTexture.NO_OVERLAY).setNormal(normal.x,normal.y,normal.z);
                }
            }
        } finally { poses.popPose(); }
    }
    private void renderPlayer(GuiGraphics g,float x,float y,float scale) {
        var player=minecraft.player;
        float body=player.yBodyRot,bodyO=player.yBodyRotO,head=player.yHeadRot,headO=player.yHeadRotO,rotation=player.getYRot(),rotationO=player.yRotO;
        float oldPitch=player.getXRot(),pitchO=player.xRotO;
        try {
            player.yBodyRot=player.yBodyRotO=player.yHeadRot=player.yHeadRotO=180+yaw;
            player.setYRot(180+yaw); player.yRotO=180+yaw; player.setXRot(pitch); player.xRotO=pitch;
            Quaternionf q=new Quaternionf().rotateZ((float)Math.PI);
            WardrobePreviewMotion.render(() -> preview.render(player,Workbench.skin().type()+"/"+Workbench.skin().id(),
                    () -> InventoryScreen.renderEntityInInventory(g,x,y,scale,new Vector3f(),q,null,player)));
        } finally {
            player.yBodyRot=body;player.yBodyRotO=bodyO;player.yHeadRot=head;player.yHeadRotO=headO;
            player.setYRot(rotation);player.yRotO=rotationO;player.setXRot(oldPitch);player.xRotO=pitchO;
        }
    }
    public void capture() { if(export==null) pendingShot=3; }
    private String writeShot(Path directory) {
        Path folder=directory==null?Workbench.assets.exports.resolve("shots"):directory;
        String name=Workbench.skin().type()+"-"+Workbench.skin().id()+"-"+String.format(Locale.ROOT,"%.3f",Workbench.motion.seconds)+"-"+System.nanoTime()+".png";
        try {
            Files.createDirectories(folder);
            try(NativeImage image=Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
                int x=(int)((leftWidth+5)*image.getWidth()/(float)width), y=(int)(43*image.getHeight()/(float)height);
                int w=(int)((width-leftWidth-rightWidth-10)*image.getWidth()/(float)width),h=(int)((height-110)*image.getHeight()/(float)height);
                try(NativeImage cropped=new NativeImage(Math.max(1,w),Math.max(1,h),false)) {
                    for(int py=0;py<h;py++) for(int px=0;px<w;px++) cropped.setPixelRGBA(px,py,image.getPixelRGBA(x+px,y+py));
                    cropped.writeToFile(folder.resolve(name));
                }
            }
            if(directory==null) { AssetWorkspace.atomic(folder.resolve(name+".json"),AssetWorkspace.JSON.toJson(settings()).getBytes(java.nio.charset.StandardCharsets.UTF_8)); Workbench.status="已截图: "+name; }
            return name;
        } catch(Exception e) { error="导出失败: "+e.getMessage(); return null; }
    }
    public boolean exporting() { return export!=null; }
    public void startExport(boolean all) {
        if(export!=null) return;
        export=new ExportJob(); export.all=all;export.count=all?Workbench.skins.size():Math.min(1200,(int)(Workbench.motion.duration*20)+1);
        export.folder=Workbench.assets.exports.resolve((all?"catalog-":"sequence-")+System.currentTimeMillis());
        export.savedSkin=Workbench.selected;export.savedTime=Workbench.motion.seconds;export.savedPlaying=Workbench.motion.playing;export.savedSettings=settings();
        export.settings=settings(); Workbench.motion.playing=false;
        if(all) { applyView(0);Workbench.select(0); } else Workbench.motion.seek(0);
    }
    private void exportFrame() {
        String file=writeShot(export.folder);
        if(file==null) { finishExport(); return; }
        JsonObject frame=settings();frame.addProperty("file",file);export.frames.add(frame);export.frame++;export.wait=0;
        if(export.frame>=export.count) { finishExport(); return; }
        if(export.all) Workbench.select(export.frame); else Workbench.motion.seek(export.frame/20f);
    }
    public void cancelExport() { if(export!=null) finishExport(); }
    private void finishExport() {
        var job=export; export=null;
        try {
            job.settings.add("frames",job.frames);job.settings.addProperty("complete",job.frame==job.count);job.settings.addProperty("fps",20);
            AssetWorkspace.atomic(job.folder.resolve("manifest.json"),AssetWorkspace.JSON.toJson(job.settings).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Workbench.status="导出完成: "+job.frames.size()+" 张 / "+job.folder.getFileName();
        } catch(Exception e) { error=e.getMessage(); }
        Workbench.select(job.savedSkin);restore(job.savedSettings);applyView(view);
        Workbench.motion.seek(job.savedTime);Workbench.motion.playing=job.savedPlaying;
    }
    public JsonObject settings() {
        JsonObject json=new JsonObject();json.addProperty("skin",Workbench.skins.isEmpty()?"":Workbench.skin().type()+"/"+Workbench.skin().id());
        json.addProperty("view",view);json.addProperty("yaw",yaw);json.addProperty("pitch",pitch);json.addProperty("zoom",zoom);json.addProperty("fov",fov);
        json.addProperty("background",background);json.addProperty("light",light);json.addProperty("action",Workbench.motion.action);
        json.addProperty("seconds",Workbench.motion.seconds);json.addProperty("speed",Workbench.motion.speed);json.addProperty("loop",Workbench.motion.loop);
        json.addProperty("left",Workbench.left);json.addProperty("offhand",Workbench.offhand);json.addProperty("revision",Workbench.revision);
        json.addProperty("duration",Workbench.motion.duration);
        json.addProperty("clip",Workbench.motion.rawClip);
        JsonObject hashes=new JsonObject();for(String path:assetPaths) try{hashes.addProperty(path,Workbench.assets.digest(path));}catch(Exception ignored){}
        json.add("resources",hashes);return json;
    }
    public void restore(JsonObject j) {
        if(j.has("yaw"))yaw=finite(j,"yaw",35,-360,360);if(j.has("pitch"))pitch=finite(j,"pitch",-15,-85,85);
        if(j.has("zoom"))zoom=finite(j,"zoom",1,.1f,4);if(j.has("fov"))fov=finite(j,"fov",70,30,110);
        if(j.has("background"))background=Math.floorMod(j.get("background").getAsInt(),3);if(j.has("light"))light=Math.floorMod(j.get("light").getAsInt(),3);
        if(j.has("view"))view=Math.floorMod(j.get("view").getAsInt(),VIEWS.length);
        if(j.has("action"))Workbench.motion.action=Math.floorMod(j.get("action").getAsInt(),PreviewMotion.ACTIONS.size());
        if(j.has("speed"))Workbench.motion.speed=finite(j,"speed",1,.1f,4);if(j.has("loop"))Workbench.motion.loop=j.get("loop").getAsBoolean();
        if(j.has("duration"))Workbench.motion.duration=finite(j,"duration",9,.1f,60);
        if(j.has("clip"))Workbench.motion.rawClip=j.get("clip").getAsString();
        if(j.has("left"))Workbench.left=j.get("left").getAsBoolean();
        if(j.has("offhand"))Workbench.offhand=j.get("offhand").getAsBoolean();
        if(j.has("seconds"))Workbench.motion.seek(finite(j,"seconds",0,0,Workbench.motion.duration));
        Workbench.equip();
    }
    private static float finite(JsonObject j,String key,float fallback,float min,float max) { float f=j.get(key).getAsFloat();return Float.isFinite(f)?Math.max(min,Math.min(max,f)):fallback; }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(export!=null) return true;
        if(button==0 && x<leftWidth && y>=66 && y<height-65) {
            int rows=Math.max(1,(height-133)/27),index=listPage*rows+((int)y-68)/27;var ids=filteredSkins();
            if(index>=0 && index<ids.size()) { Workbench.select(ids.get(index));return true; }
        }
        if(button==0 && y>=height-86 && y<=height-67 && x>leftWidth && x<width-rightWidth) {seek(x);return true;}
        if(button==0 && x>width-rightWidth && y>=244 && y<height-111) {
            int rows=Math.max(0,(height-350)/14),index=fieldPage*rows+((int)y-244)/14;var fields=filteredFields();
            if(index>=0 && index<fields.size()) {fieldIndex=fields.get(index);value.setValue(leaves.get(fieldIndex).value());setFocused(value);return true;}
        }
        return super.mouseClicked(x,y,button);
    }
    private void seek(double x) { Workbench.motion.playing=false;Workbench.motion.seek((float)((x-leftWidth-10)/(width-leftWidth-rightWidth-20)*Workbench.motion.duration)); }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if(export!=null)return true;
        if(button==0 && x>leftWidth && x<width-rightWidth) {
            if(y>=height-86 && y<=height-67)seek(x);else if(y>=43 && y<height-88){yaw+=dx*.7f;pitch=Math.max(-85,Math.min(85,pitch+(float)dy*.7f));}
            return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(x>leftWidth && x<width-rightWidth) {zoom=Math.max(.1f,Math.min(4,zoom+(float)vertical*.1f));fov=Math.max(30,Math.min(110,fov-(float)vertical*2));return true;}
        if(x<leftWidth)listPage=Math.max(0,listPage-(int)vertical);else fieldPage=Math.max(0,fieldPage-(int)vertical);return true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(export!=null){if(key==GLFW.GLFW_KEY_ESCAPE)cancelExport();return true;}
        if((value!=null&&value.isFocused())||(search!=null&&search.isFocused())||(fieldSearch!=null&&fieldSearch.isFocused()))return super.keyPressed(key,scan,modifiers);
        if(key==GLFW.GLFW_KEY_SPACE){Workbench.motion.playing=!Workbench.motion.playing;return true;}
        if(key==GLFW.GLFW_KEY_LEFT||key==GLFW.GLFW_KEY_RIGHT){Workbench.motion.playing=false;Workbench.motion.seek(Workbench.motion.seconds+(key==GLFW.GLFW_KEY_LEFT?-.05f:.05f));return true;}
        if(key==GLFW.GLFW_KEY_F2){capture();return true;}if(key==GLFW.GLFW_KEY_F6){Workbench.reload(true);return true;}
        if(key==GLFW.GLFW_KEY_E){effect();return true;}
        if(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN){Workbench.select(Workbench.selected+(key==GLFW.GLFW_KEY_PAGE_UP?-1:1));return true;}
        return super.keyPressed(key,scan,modifiers);
    }
    private void cycleClip() {
        try {
            String id=Workbench.skin().id();
            if(!Set.of("usp_s","deagle","ct_knife","t_knife").contains(id)) { error="此皮肤通过输入序列预览动作";return; }
            var animations=Workbench.assets.read("assets/habitrain_skins/geometry/"+id+".json").getAsJsonObject("animations");
            var clips=new ArrayList<>(animations.keySet());int next=Math.floorMod(clips.indexOf(Workbench.motion.rawClip)+1,clips.size());
            Workbench.motion.rawClip=clips.get(next);Workbench.motion.seek(0);error="";
        } catch(Exception e){error=e.getMessage();}
    }
    private void effect() {
        if(minecraft.level==null || minecraft.player==null){applyView(2);return;}
        var pos=minecraft.player.getEyePosition().add(minecraft.player.getLookAngle().scale(3));
        if(Workbench.skin().id().equals("black_hole")) minecraft.level.addParticle(com.mike.habitrainskins.effect.BlackHoleParticles.BLACK_HOLE_CORE,pos.x,pos.y,pos.z,0,0,0);
        else for(int i=0;i<20;i++) minecraft.level.addParticle(Workbench.skin().id().equals("emerald_claw")
                ? com.mike.habitrainskins.effect.EmeraldClawParticles.EMERALD_SHARD : net.minecraft.core.particles.ParticleTypes.END_ROD,
                pos.x,pos.y,pos.z,Math.sin(i)*.05,.04,Math.cos(i)*.05);
        Workbench.status="已在本地场景触发视觉粒子";
    }
}
