package org.yomgaq.urmanrun;
import crosby.binary.osmosis.OsmosisReader;
import org.openstreetmap.osmosis.core.container.v0_6.EntityContainer;
import org.openstreetmap.osmosis.core.domain.v0_6.*;
import org.openstreetmap.osmosis.core.task.v0_6.Sink;
import java.nio.file.*;import java.util.*;import java.util.zip.*;import javax.xml.stream.*;
/** Pinned PBF to streaming OSM XML, no external binary. */
final class PbfXml {
 static void write(Path pbf,Path xml)throws Exception{
  try(var out=new GZIPOutputStream(Files.newOutputStream(xml),65536)){
   var x=XMLOutputFactory.newFactory().createXMLStreamWriter(out,"UTF-8");
   x.writeStartDocument("UTF-8","1.0");x.writeStartElement("osm");x.writeAttribute("version","0.6");
   var reader=new OsmosisReader(pbf.toFile());
   reader.setSink(new Sink(){
    public void initialize(Map<String,Object> m){}
    public void process(EntityContainer e){try{
      var v=e.getEntity();
      if(v instanceof Node n){x.writeStartElement("node");id(n);x.writeAttribute("lat",""+n.getLatitude());x.writeAttribute("lon",""+n.getLongitude());}
      else if(v instanceof Way w){x.writeStartElement("way");id(w);for(WayNode n:w.getWayNodes()){x.writeEmptyElement("nd");x.writeAttribute("ref",""+n.getNodeId());}}
      else if(v instanceof Relation r){x.writeStartElement("relation");id(r);for(RelationMember m:r.getMembers()){x.writeEmptyElement("member");x.writeAttribute("ref",""+m.getMemberId());x.writeAttribute("type",m.getMemberType().name().toLowerCase(Locale.ROOT));x.writeAttribute("role",m.getMemberRole());}}
      else return;
      for(Tag t:v.getTags()){x.writeEmptyElement("tag");x.writeAttribute("k",t.getKey());x.writeAttribute("v",t.getValue());}x.writeEndElement();
     }catch(XMLStreamException ex){throw new IllegalStateException(ex);}}
    void id(Entity e)throws XMLStreamException{x.writeAttribute("id",""+e.getId());}
    public void complete(){} public void close(){}
   });reader.run();x.writeEndElement();x.writeEndDocument();x.close();
  }
 }
}
