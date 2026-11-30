package com.wanfo.bi.ai;
import com.lowagie.text.pdf.*;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.nio.charset.StandardCharsets;
import java.util.*;
import tools.jackson.databind.ObjectMapper;

/** Separate bounded JVM entry point. No Spring context, credentials, filesystem filenames or network fetching. */
public final class AiPdfWorker {
 public static void main(String[] args){
  PdfReader reader=null;
  try{
   byte[] input=System.in.readNBytes(2*1024*1024+1);if(input.length<5||input.length>2*1024*1024)throw new IllegalArgumentException();
   reader=new PdfReader(input);if(reader.isEncrypted()||reader.getNumberOfPages()>50||reader.getNumberOfPages()<1)throw new IllegalArgumentException();
   var catalog=reader.getCatalog();if(catalog.get(PdfName.OPENACTION)!=null||catalog.get(PdfName.AA)!=null)throw new IllegalArgumentException();
   var names=PdfReader.getPdfObject(catalog.get(PdfName.NAMES));if(names instanceof PdfDictionary dictionary&&(dictionary.get(PdfName.JAVASCRIPT)!=null||dictionary.get(PdfName.EMBEDDEDFILES)!=null))throw new IllegalArgumentException();
   var extractor=new PdfTextExtractor(reader);var pages=new ArrayList<String>();int characters=0;
   for(int page=1;page<=reader.getNumberOfPages();page++){
    if(reader.getPageN(page).get(PdfName.AA)!=null)throw new IllegalArgumentException();
    String text=extractor.getTextFromPage(page).replace("\r\n","\n").replace('\r','\n').strip();
    characters+=text.length();if(characters>100000||text.indexOf('\0')>=0)throw new IllegalArgumentException();pages.add(text);
   }
   byte[] output=new ObjectMapper().writeValueAsString(pages).getBytes(StandardCharsets.UTF_8);if(output.length>1024*1024)throw new IllegalArgumentException();
   System.out.write(output);System.out.flush();
  }catch(Throwable rejected){System.exit(2);}finally{if(reader!=null)reader.close();}
 }
}
