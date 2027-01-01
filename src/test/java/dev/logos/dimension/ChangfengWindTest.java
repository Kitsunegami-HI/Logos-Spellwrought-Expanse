package dev.logos.dimension;

import com.google.gson.*;
import dev.logos.dimension.wind.ChangfengWind;
import dev.logos.dimension.wind.WindField;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 长风平原名副其实的几条：长坡绵延而不陡、草成浪而不成墙、草和阵风朝同一个方向。 */
class ChangfengWindTest {
    private static JsonObject json(String path)throws IOException{
        try(var input=ChangfengWindTest.class.getResourceAsStream(path)){
            assertNotNull(input,path);
            return JsonParser.parseReader(new InputStreamReader(input,StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    private static JsonObject worldgen(String path)throws IOException{return json("/data/logos_dimension/worldgen/"+path+".json");}

    @Test void gustsTravelDownwindWithoutJumps(){
        for(long t:new long[]{0,73,199,200,123456789L})for(int x=-200;x<=200;x+=7){
            double g=ChangfengWind.gust(x,31,t);
            assertTrue(g>=0&&g<=1,"阵风越界："+g);
            // 过一刻，浪头整体往 +X 走 SPEED 格。
            assertEquals(g,ChangfengWind.gust(x+ChangfengWind.SPEED,31,t+1),1e-6);
            assertTrue(Math.abs(ChangfengWind.gust(x,31,t+1)-g)<.06,"阵风跳变");
        }
        assertEquals(ChangfengWind.LENGTH,ChangfengWind.SPEED*ChangfengWind.PERIOD,1e-9,"周期取余处必须正好是一整道浪");
    }

    @Test void theWindNeverStops(){
        for(long t=0;t<24000;t+=11)
            assertTrue(ChangfengWind.strength(WindField.sample(t,false,false))>=ChangfengWind.FLOOR);
    }

    /** 坡顶与坡谷沿噪声值交替，形成一道接一道的长坡；高差不大，麦田附近放平。 */
    @Test void terrainRollsInLongGentleSwells()throws Exception{
        var root=worldgen("density_function/changfeng/rise").toString();
        var splines=new ArrayList<JsonArray>();
        collectSplines(JsonParser.parseString(root),splines);
        var crests=splines.stream().filter(p->p.size()>2).findFirst().orElseThrow();
        for(int i=1;i<crests.size();i++){
            double a=crests.get(i-1).getAsJsonObject().get("value").getAsDouble(),b=crests.get(i).getAsJsonObject().get("value").getAsDouble();
            assertTrue(a*b<0,"坡顶与坡谷应当交替");
            assertTrue(Math.abs(a-b)<=8,"长坡起伏过大，不再是平原");
        }
        assertTrue(crests.size()>=9,"长坡道数太少，连绵不起来");
        assertTrue(root.contains("logos_dimension:wheat/rarity"),"麦田平原需要平地");
        for(String user:new String[]{"terrain","depth","surface"})
            assertTrue(worldgen("density_function/changfeng/"+user).toString().contains("logos_dimension:changfeng/rise"),user+" 没有跟随同一份起伏");
    }
    private static void collectSplines(JsonElement e,List<JsonArray> out){
        if(e.isJsonArray())for(var c:e.getAsJsonArray())collectSplines(c,out);
        else if(e.isJsonObject())for(var c:e.getAsJsonObject().entrySet()){
            if(c.getKey().equals("points"))out.add(c.getValue().getAsJsonArray());
            collectSplines(c.getValue(),out);
        }
    }

    /** 各层互相引用时不能成环，否则整个维度加载不了。 */
    @Test void densityLayersHaveNoCycle()throws Exception{
        var router=worldgen("noise_settings/journey").getAsJsonObject("noise_router");
        for(String key:new String[]{"final_density","depth","preliminary_surface_level"})visit(router.get(key),new ArrayDeque<>(),new HashSet<>());
    }
    private static void visit(JsonElement e,Deque<String> path,Set<String> done)throws IOException{
        if(e.isJsonArray())for(var c:e.getAsJsonArray())visit(c,path,done);
        else if(e.isJsonObject())for(var c:e.getAsJsonObject().entrySet()){if(!c.getKey().equals("noise"))visit(c.getValue(),path,done);}
        else if(e.isJsonPrimitive()&&e.getAsString().startsWith("logos_dimension:")){
            String id=e.getAsString();
            assertFalse(path.contains(id),"密度函数成环："+path+" -> "+id);
            if(!done.add(id))return;
            path.addLast(id);visit(worldgen("density_function/"+id.substring("logos_dimension:".length())),path,done);path.removeLast();
        }
    }

    /** 草簇不再随机旋转：沿风向的卡片，正反两面都必须朝东倒，所以背面的贴图左右翻转。 */
    @Test void everyGrassCardLeansTheSameWay()throws Exception{
        for(String part:new String[]{"short_%d","tall_%d_lower","tall_%d_upper"})for(int v=0;v<3;v++)for(int layout=0;layout<3;layout++){
            String name=String.format(part,v)+"_"+layout;
            for(var e:json("/assets/logos_dimension/models/block/changfeng/"+name+".json").getAsJsonArray("elements")){
                var element=e.getAsJsonObject();var faces=element.getAsJsonObject("faces");
                double angle=element.getAsJsonObject("rotation").get("angle").getAsDouble();
                boolean alongX=faces.has("south");
                // 正面：沿 x 的卡片看南面，沿 z 的卡片看西面，贴图右侧分别是 +x 与 +z。
                boolean right=u(faces,alongX?"south":"west"),back=u(faces,alongX?"north":"east");
                assertNotEquals(right,back,name+" 正反两面倒向不同");
                double downwind=(alongX?Math.cos(Math.toRadians(angle)):Math.sin(Math.toRadians(angle)))*(right?1:-1);
                assertTrue(downwind>0,name+" 有一片逆着风倒");
            }
        }
    }
    private static boolean u(JsonObject faces,String face){
        var uv=faces.getAsJsonObject(face).getAsJsonArray("uv");return uv.get(0).getAsDouble()<uv.get(2).getAsDouble();
    }
}
