package org.yomgaq.urmanrun;

import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import org.locationtech.jts.geom.*;import org.yomgaq.analysis.*;import org.yomgaq.geo.*;import org.yomgaq.osm.*;
import java.nio.file.*;import java.util.*;import java.util.regex.*;import java.security.*;
import static org.yomgaq.urmanrun.Barabus.*;

/** Territorial assignment is a join, not Voronoi. Only published explicit addresses are eligible. */
public final class Aybolit {
 static final String[] MODES={"therapy","infectious","diabetes"};
 static final String DIABETES_SOURCE="https://base.garant.ru/414458659/";
 static final int[] SPEEDS={2,3,4,5};
 static final int DETAIL_Z=15;
 static final Map<String,String> ALIASES=new LinkedHashMap<>();
 static {
  for(String s:new String[]{"Маршала Чуйкова|Чуйкова","Фатыха Амирхана|Амирхана","Мусина","Адоратского","Кадышевская","Проспект Ямашева|Ямашева","Академика Лаврентьева|Лаврентьева","Гаврилова","Проспект Победы|Пр. Победы","Академика Сахарова|Сахарова","Академика Глушко|Глушко","Рашида Вагапова|Вагапова","Хайдара Бигичева|Бигичева","Джаудата Файзи|Файзи","Мамадышский тракт","Дуслык","Переулок Дуслык|Пер.Дуслык","Туганлык","Ауфара Закиева|Закиева","Новоселья","Тыныч","Крутая","Магистральная","Кайбицкая|Кайбицкой","Минская","Ломжинская","Юлиуса Фучика|Ю. Фучика","Чишмяле","Ноксинский спуск|Н. Спуск","Чингиза Айтматова|Ч. Айтматова","Академика Завойского|Завойского"}){
   String[] a=s.split("\\|");for(String n:a)ALIASES.put(norm(n),norm(a[0]));
  }
 }
 static String norm(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[^а-яa-z0-9/]+"," ").strip().replaceAll(" +"," ");}
 static String number(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\s+","").replaceAll("[.,]+$","").replace('a','а').replace('b','б').replace('c','с');}
 static String street(String s){String n=norm(s).replaceFirst("^(улица|ул) ","").replaceFirst(" (улица|ул)$","").replaceFirst("^(проспект) ","");String a=ALIASES.get(n);if(a==null)a=ALIASES.get("проспект "+n);return a==null?n:a;}
 static String key(String street,String number){return street(street)+"|"+number(number);}
 static String addressKey(String addr){var m=Pattern.compile("^(.*?)\\s+(\\d+[\\p{L}0-9/ -]*)$").matcher(addr);return m.matches()?key(m.group(1),m.group(2)):"";}
 record Assignment(String clinic, String section, String source){}
 record Facility(String id,JsonNode data,Geometry shape,Geometry own,double lon,double lat){}
 record Intake(List<Facility> clinics, Inputs input, Map<String,Assignment> assignments, Set<String> conflicts, Set<String> sourceKeys, int skippedRows){}
 static Intake intake(Path pbf,Path catalog,Path data)throws Exception{
  OsmData osm=DataLoader.load(pbf);
  Boundary city=Boundary.build(osm,Boundary.KAZAN_RELATION);
  Buildings b=new Buildings(osm,city);
  Map<String,List<Place.Building>> byAddress=new HashMap<>();
  for(var h:b.buildings){String k=key(h.tags.getOrDefault("addr:street",h.tags.getOrDefault("addr:place","")),h.tags.getOrDefault("addr:housenumber",""));byAddress.computeIfAbsent(k,x->new ArrayList<>()).add(h);}
  List<Facility> clinics=new ArrayList<>();
  Map<String,Place.Entrance> doors=new HashMap<>();for(var e:b.entrances)doors.put(e.id,e);
  for(JsonNode f:J.readTree(data.resolve("facilities.json").toFile())){
   var poi=f.has("osmPoi")?osm.nodes.get(f.path("osmPoi").asLong()):null;
   var candidates=b.buildings.stream().filter(h->h.id.equals(f.path("osmBuilding").asText())&&(poi==null||h.geometry.covers(Geo.point(poi.lon(),poi.lat())))).toList();
   if(candidates.size()!=1)throw new IllegalArgumentException("Clinic address ambiguous "+f+" candidates="+candidates.size());
   var h=candidates.get(0);List<Point> points=new ArrayList<>();
   for(String id:h.entrances){var e=doors.get(id);if(e!=null && !Set.of("service","emergency","exit").contains(e.node.tags().getOrDefault("entrance","")))points.add(Geo.point(e.node.lon(),e.node.lat()));}
   Geometry shape=poi!=null?Geo.GF.createPoint(org.locationtech.jts.operation.distance.DistanceOp.nearestPoints(h.geometry.getBoundary(),Geo.point(poi.lon(),poi.lat()))[0]):points.isEmpty()||f.path("boundaryOnly").asBoolean()?h.geometry.getBoundary():Geo.GF.createMultiPoint(points.toArray(Point[]::new));
   Point p=poi==null?h.geometry.getInteriorPoint():Geo.point(poi.lon(),poi.lat());clinics.add(new Facility(f.path("id").asText(),f,shape,h.geometry,p.getX(),p.getY()));
   System.out.println("Clinic "+f.path("id").asText()+" "+h.id+" "+p+" entrances "+points.size());
  }
  Map<String,Assignment> ass=new TreeMap<>();Set<String> conflicts=new TreeSet<>(),sourceKeys=new TreeSet<>();
  // Recognize named street followed by explicit house numbers, not apartment suffixes or guessed ranges.
  String pattern=ALIASES.keySet().stream().sorted(Comparator.comparingInt(String::length).reversed()).map(k->Pattern.quote(k).replace(" ","\\E[ .]*\\Q")).reduce((a,c)->a+"|"+c).orElseThrow();
  Pattern streets=Pattern.compile("(?<![а-я])("+pattern+")(?![а-я])",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
  Pattern nums=Pattern.compile("(?<![\\p{L}\\d/-])(\\d+[а-я]?(?:/\\d+[а-я]?|/[ivx]+)?)(?![\\p{L}\\d/-])",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
  int skipped=0;
  for(JsonNode row:J.readTree(data.resolve("territories-raw.json").toFile()).path("rows")){
   String clinic=row.path("facility").asText(),raw=row.path("addresses").asText().toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\([^)]*\\)"," ").replaceAll("\\bкв\\..*$","").replaceAll("\\bдом\\b|\\bд\\."," ");
   if(clinics.stream().noneMatch(f->f.id.equals(clinic))){skipped++;continue;}
   var m=streets.matcher(raw);List<int[]> spans=new ArrayList<>();List<String> names=new ArrayList<>();
   while(m.find()){spans.add(new int[]{m.start(),m.end()});names.add(street(m.group()));}
   if(spans.isEmpty()){skipped++;continue;}
   for(int i=0;i<spans.size();i++){
    String tail=raw.substring(spans.get(i)[1],i+1<spans.size()?spans.get(i+1)[0]:raw.length());
    // Ranges and roman-only fragments deliberately not expanded.
    var nm=nums.matcher(tail);
    while(nm.find()){
     String k=names.get(i)+"|"+number(nm.group(1));sourceKeys.add(k);
     var a=new Assignment(clinic,row.path("district").asText(),row.path("source").asText());
     Assignment old=ass.putIfAbsent(k,a);if(old!=null&&!old.clinic.equals(clinic))conflicts.add(k);
    }
   }
  }
  conflicts.forEach(ass::remove);
  // A repeated address across different OSM buildings is not necessarily the same physical house.
  for(String k:new ArrayList<>(ass.keySet()))if(byAddress.getOrDefault(k,List.of()).stream().filter(h->residential(h.tags)).count()>1){conflicts.add(k);ass.remove(k);}
  System.out.println("Source keys "+sourceKeys.size()+", conflicts "+conflicts.size()+", unmatched "+sourceKeys.stream().filter(k->!byAddress.containsKey(k)).count()+" skipped rows "+skipped);
  b=null;byAddress.clear();doors.clear();System.gc(); // inputs uses the same housing/codificator weight model and barrier check.
  Inputs in=inputs(osm,catalog,null,city);
  return new Intake(clinics,in,ass,conflicts,sourceKeys,skipped);
 }
 static record Route(int best,Snap snap,double distance){}
 static Route route(Network g,Result r,List<Snap> snaps,int bit){
  int best=-1;Snap at=null;double distance=Double.POSITIVE_INFINITY;
  for(Snap s:snaps)for(int v:g.states.get(s.vertex()))if((g.outgoing[v]&bit)!=0&&r.root()[v]>=0){double d=s.m()+r.d()[v];if(d<distance){distance=d;best=v;at=s;}}
  return new Route(best,at,distance);
 }
 /** Keep address details in small spatial cells. The frontend requests cells only on click. */
 static ArrayNode writeDetailCells(ArrayNode rows,Path root)throws Exception{
  Map<String,ArrayNode> cells=new TreeMap<>();
  for(JsonNode h:rows){int x=(int)Math.floor(Tiles.wx(h.get(3).asDouble(),DETAIL_Z)/Tiles.SIZE),y=(int)Math.floor(Tiles.wy(h.get(4).asDouble(),DETAIL_Z)/Tiles.SIZE);cells.computeIfAbsent(x+"/"+y,k->J.createArrayNode()).add(h);}
  ArrayNode keys=J.createArrayNode();for(var e:cells.entrySet()){Path file=root.resolve(e.getKey()+".json");Files.createDirectories(file.getParent());J.writeValue(file.toFile(),e.getValue());keys.add(e.getKey());}return keys;
 }
 static void calculate(Intake in,Network g,Path pages,int max)throws Exception{
  Files.createDirectories(pages);var summary=J.createObjectNode();summary.put("model","aybolit-v2");summary.put("sourceAddressKeys",in.sourceKeys.size());summary.put("addressConflicts",in.conflicts.size());summary.put("excludedSourceRows",in.skippedRows);summary.put("houses",in.input.houses());summary.put("origins",in.input.origins().size());
  summary.set("speeds",J.valueToTree(SPEEDS));summary.put("maxZoom",max);summary.put("normMinutes",60);summary.put("detailZoom",DETAIL_Z);summary.put("partial",true);
  ArrayNode fs=summary.putArray("facilities");for(var f:in.clinics){ObjectNode row=(ObjectNode)f.data.deepCopy();row.put("lon",f.lon).put("lat",f.lat);fs.add(row);}
  var profiles=summary.putObject("profiles");List<Origin> origins=in.input.origins();
  Map<String,Integer> ci=new HashMap<>();for(int i=0;i<in.clinics.size();i++)ci.put(in.clinics.get(i).id,i);
  var houseGroups=new ArrayList<List<Integer>>();for(int i=0;i<in.clinics.size();i++)houseGroups.add(new ArrayList<>());
  for(int i=0;i<origins.size();i++){var a=in.assignments.get(addressKey(origins.get(i).address()));if(a!=null)houseGroups.get(ci.get(a.clinic)).add(i);}
  List<Snap>[] hs=new List[origins.size()];for(int i=0;i<hs.length;i++){var h=origins.get(i);hs[i]=g.snap(h.origin(),h.own(),in.input.obstacles(),false);}
  List<Snap>[] fsnap=new List[in.clinics.size()];for(int i=0;i<fsnap.length;i++){var f=in.clinics.get(i);fsnap[i]=g.snap(f.shape,f.own,in.input.obstacles(),true);}

  for(String mode:MODES){List<Tiles.Mark> gray=new ArrayList<>();for(var h:origins){var a=in.assignments.get(addressKey(h.address()));if(!mode.equals("diabetes")&&(a==null||mode.equals("infectious")&&!a.clinic.startsWith("gkb7-")))gray.add(Tiles.dot(h.lon(),h.lat(),0x88777777,1,90));}Tiles.render(mode+"-unknown",gray,pages,max);}
  for(int p=0;p<4;p++){
   int bit=1<<p;
   for(String mode:MODES){
    double[] distances=new double[origins.size()];Arrays.fill(distances,-2);
    List<List<Tiles.Mark>> marks=new ArrayList<>();for(int k:SPEEDS)marks.add(new ArrayList<>());
    ArrayNode details=J.createArrayNode();double assigned=0,unreachable=0,unknown=0;int assignedCount=0;Set<String> houseIds=new HashSet<>();double[] within=new double[SPEEDS.length];double[] above=new double[SPEEDS.length];
    for(int j=0;j<in.clinics.size();j++){
     if(mode.equals("infectious")&&!in.clinics.get(j).id.equals("gkb7-2"))continue;
     if(mode.equals("diabetes")&&!in.clinics.get(j).id.equals("ked"))continue;
     if(!mode.equals("diabetes")&&in.clinics.get(j).id.equals("ked"))continue;
     List<Integer> ids=new ArrayList<>(houseGroups.get(j));
     if(mode.equals("diabetes"))for(int i=0;i<origins.size();i++)ids.add(i);
     if(mode.equals("infectious"))ids.addAll(houseGroups.get(ci.get("gkb7-1")));
     if(ids.isEmpty())continue;
     var f=in.clinics.get(j);List<Seed> seeds=new ArrayList<>();
     for(var s:fsnap[j])for(int v:g.states.get(s.vertex()))seeds.add(new Seed(v,s.m(),j));
     Result r=g.search(seeds,bit);double[] load=new double[g.n];double[] farthest=new double[g.n];
     for(int i:ids){
      var h=origins.get(i);var a=mode.equals("diabetes")?new Assignment("ked","—",DIABETES_SOURCE):in.assignments.get(addressKey(h.address()));assigned+=h.weight();assignedCount++;houseIds.add(h.house());
      Route rt=route(g,r,hs[i],bit);int best=rt.best;double d=rt.distance;distances[i]=best<0?-1:d;
      if(best<0)unreachable+=h.weight();
      else {load[best]+=h.weight();farthest[best]=Math.max(farthest[best],d);for(int k=0;k<SPEEDS.length;k++){if(d<=1000*SPEEDS[k])within[k]+=h.weight();else above[k]+=h.weight();}}
      for(int k=0;k<SPEEDS.length;k++){
       int color=best<0?0xff7f3c9d:d<=1000*SPEEDS[k]?0xff008c52:0xffd7252b;
       marks.get(k).add(Tiles.dot(h.lon(),h.lat(),color,h.weight(),95));
       if(best>=0&&rt.snap.m()>.02){var v=g.v[best];marks.get(k).add(Tiles.line(rt.snap.lon(),rt.snap.lat(),v.lon,v.lat,color,h.weight(),1));}
      }
      details.add(arr(h.house(),h.door(),h.address(),h.lon(),h.lat(),round(h.weight()),h.weightSource(),j,best<0?-1:round(d),a.section,a.source,a.clinic));
     }
     for(int q=r.settled()-1;q>=0;q--){
      int v=r.order()[q];if(load[v]<=0)continue;int parent=r.parent()[v];var a=g.v[v];
      double lon=a.lon,lat=a.lat,d2=0;
      if(parent>=0){var b=g.v[parent];lon=b.lon;lat=b.lat;d2=r.d()[parent];load[parent]+=load[v];farthest[parent]=Math.max(farthest[parent],farthest[v]);}
      else{ // End at the actual ingress point selected by the seed, never at clinic centroid.
       for(var s:fsnap[j])if(g.states.get(s.vertex()).length>0&&Arrays.stream(g.states.get(s.vertex())).anyMatch(x->x==v)&&Math.abs(s.m()-r.d()[v])<1e-6){lon=s.lon();lat=s.lat();break;}
      }
      if(Math.abs(a.lon-lon)+Math.abs(a.lat-lat)<1e-10)continue;
      double d1=r.d()[v];for(int k=0;k<SPEEDS.length;k++){
       double lim=1000*SPEEDS[k];
       if(d1>lim&&d2<lim){double t=(d1-lim)/(d1-d2),x=a.lon+(lon-a.lon)*t,y=a.lat+(lat-a.lat)*t;marks.get(k).add(Tiles.line(a.lon,a.lat,x,y,0xffd7252b,load[v],2));marks.get(k).add(Tiles.line(x,y,lon,lat,0xff008c52,load[v],1));}
       else marks.get(k).add(Tiles.line(a.lon,a.lat,lon,lat,d1>lim?0xffd7252b:0xff008c52,load[v],d1>lim?2:1));
      }
     }
    }
    for(int i=0;i<origins.size();i++)if(distances[i]==-2){var h=origins.get(i);unknown+=h.weight();}
    if(Math.abs(assigned+unknown-in.input.weight())>1e-4)throw new AssertionError("Weight accounting");
    ObjectNode info=profiles.putObject(mode+"-"+PROFILE[p]);info.put("potentialScenario",mode.equals("diabetes"));info.put("assignedWeight",round(assigned)).put("unknownWeight",round(unknown)).put("unreachableWeight",round(unreachable)).put("assignedOrigins",assignedCount).put("assignedHouses",houseIds.size());info.set("within",J.valueToTree(within));info.set("above",J.valueToTree(above));
    info.set("detailCells",writeDetailCells(details,pages.resolve("details").resolve(mode+"-"+PROFILE[p])));
    for(int k=0;k<SPEEDS.length;k++){if(Math.abs(within[k]+above[k]+unreachable-assigned)>1e-4)throw new AssertionError("Norm accounting");Tiles.render(mode+"-"+PROFILE[p]+"-"+SPEEDS[k],marks.get(k),pages,max);}
    System.out.printf(Locale.ROOT,"%s %s: houses=%d, weight=%.1f unknown=%.1f unreachable=%.1f%n",mode,PROFILE[p],houseIds.size(),assigned,unknown,unreachable);
   }
  }
  J.writeValue(pages.resolve("manifest.json").toFile(),summary);Files.writeString(pages.resolve(".nojekyll"),"");
 }
 public static void main(String[] args)throws Exception{
  if(args.length!=5)throw new IllegalArgumentException("pbf catalog.json dataDir outputDir maxZoom");
  Path pbf=Path.of(args[0]),cat=Path.of(args[1]),data=Path.of(args[2]),pages=Path.of(args[3]);int max=Integer.parseInt(args[4]);if(max<8||max>18)throw new IllegalArgumentException("zoom");
  Intake intake=intake(pbf,cat,data);System.gc();
  Path xml=Files.createTempFile("aybolit-", ".osm.gz");try{PbfXml.write(pbf,xml);Network g=walking(xml);calculate(intake,g,pages,max);}finally{Files.deleteIfExists(xml);}
 }
}
