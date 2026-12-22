package org.yomgaq.urmanrun;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AybolitTest {
 @Test void exactAddress(){
  assertEquals(Aybolit.key("Чуйкова","54"),Aybolit.addressKey("улица Маршала Чуйкова 54"));
  assertEquals(Aybolit.key("Проспект Ямашева","100А"),Aybolit.addressKey("проспект Ямашева 100а"));
  assertEquals(Aybolit.key("Бигичева","13а"),Aybolit.addressKey("улица Хайдара Бигичева 13А"));
  assertNotEquals(Aybolit.key("Адоратского","40"),Aybolit.key("Адоратского","40а"));
  assertNotEquals(Aybolit.key("Кадышевская","5"),Aybolit.key("5-я Кадышевская","5"));
 }
 @Test void assignedClinicNotNearest(){
  Walk.vs.clear();for(int i=0;i<4;i++)new Walk.V(55.8,49+i*.001).index();
  var g=new Barabus.Network(java.util.List.of(new Barabus.Arc(0,1,100,15),new Barabus.Arc(0,2,200,1)),4,new int[]{0,1,2,3});
  var home=java.util.List.of(new Barabus.Snap(0,5,49,55.8));
  var nearest=g.search(java.util.List.of(new Barabus.Seed(1,0,1),new Barabus.Seed(2,10,2)),1);
  var assigned=g.search(java.util.List.of(new Barabus.Seed(2,10,2)),1);
  assertEquals(105,Aybolit.route(g,nearest,home,1).distance(),1e-9);
  assertEquals(215,Aybolit.route(g,assigned,home,1).distance(),1e-9);
  var strict=g.search(java.util.List.of(new Barabus.Seed(2,10,2)),8);
  assertEquals(-1,Aybolit.route(g,strict,home,8).best());
  assertTrue(Double.isInfinite(Aybolit.route(g,assigned,java.util.List.of(),1).distance()));
  Walk.vs.clear();
 }
 @Test void detailsAreSpatiallyPartitioned(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tmp)throws Exception{
  var rows=Barabus.J.createArrayNode();rows.add(Barabus.arr("a","door","address",49.1,55.8));rows.add(Barabus.arr("b","door","address",49.3,55.8));
  var keys=Aybolit.writeDetailCells(rows,tmp);assertEquals(2,keys.size());int count=0;
  for(var k:keys)count+=Barabus.J.readTree(tmp.resolve(k.asText()+".json").toFile()).size();assertEquals(2,count);
 }
 @Test void travelThresholds(){for(int speed:Aybolit.SPEEDS)assertEquals(60.0,1000*speed*60.0/(1000*speed));}
}
