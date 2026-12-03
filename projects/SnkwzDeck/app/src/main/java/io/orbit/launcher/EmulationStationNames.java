package io.orbit.launcher;
import java.io.*;
import javax.xml.parsers.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Reads only game path/name; all launch/configuration elements are ignored. */
final class EmulationStationNames {
    static PegasusMedia.Document parse(RomScanEngine.Entry entry,byte[] bytes,RomScanEngine.Control control)throws IOException{
        PegasusMedia.Document document=new PegasusMedia.Document();document.entry=entry;
        // Android SAX implementations differ in optional feature support; reject DTDs before parsing.
        String markup=new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1).replace("\u0000","");
        if(markup.toUpperCase(java.util.Locale.ROOT).contains("<!DOCTYPE"))throw new IOException("游戏名称清单不支持 DOCTYPE/外部实体");
        try{SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(false);
            try{factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);}catch(ParserConfigurationException|SAXException unsupported){}
            for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities"})try{factory.setFeature(feature,false);}catch(ParserConfigurationException|SAXException unsupported){}
            DefaultHandler handler=new DefaultHandler(){PegasusMedia.Game game;StringBuilder text=new StringBuilder();int count;
                public InputSource resolveEntity(String p,String s){return new InputSource(new StringReader(""));}
                public void startElement(String u,String l,String q,Attributes a)throws SAXException{try{control.checkpoint();}catch(IOException e){throw new SAXException(e);}text.setLength(0);if(q.equals("game")){if(++count>500000)throw new SAXException("游戏名称清单条目过多");game=new PegasusMedia.Game();game.defaults=java.util.Collections.emptyList();}}
                public void characters(char[] b,int s,int n)throws SAXException{if(text.length()+n>65536)throw new SAXException("名称字段过长");text.append(b,s,n);}
                public void endElement(String u,String l,String q){if(game==null)return;String value=text.toString().trim();if(q.equals("name"))game.title=value;if(q.equals("path")&&!value.isEmpty())game.files.add(value);if(q.equals("game")){if(game.title!=null&&!game.files.isEmpty())document.games.add(game);game=null;}}
            };factory.newSAXParser().parse(new ByteArrayInputStream(bytes),handler);return document;
        }catch(Exception e){control.io.check();throw new IOException("读取 EmulationStation 名称失败："+entry.path+"："+e.getMessage(),e);}
    }
}
