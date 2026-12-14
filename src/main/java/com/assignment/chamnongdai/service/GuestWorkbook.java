package com.assignment.chamnongdai.service;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

/** Reads a single tabular XLSX sheet. External links, formulas and macros are outside the import format. */
final class GuestWorkbook {
    private GuestWorkbook() {}
    private static final String XML_NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final int MAX_EXPANDED=3_000_000;

    static List<List<String>> read(byte[] content) {
        Map<String,byte[]> parts=new HashMap<>();
        int expanded=0,count=0;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            byte[] buffer=new byte[8192];
            while((entry=zip.getNextEntry())!=null) {
                String name=entry.getName();
                if(++count>100 || name.contains("..") || name.startsWith("/") || name.contains("\\") ||
                        name.endsWith(".bin") || name.startsWith("xl/externalLinks/"))
                    throw new IllegalArgumentException("Unsupported workbook archive.");
                boolean keep=name.equals("xl/sharedStrings.xml") || name.matches("xl/worksheets/[^/]+\\.xml") ||
                        name.equals("xl/workbook.xml") || name.equals("[Content_Types].xml");
                var bytes=new ByteArrayOutputStream();
                int n;
                while((n=zip.read(buffer))!=-1) {
                    expanded+=n;
                    if(expanded>MAX_EXPANDED) throw new IllegalArgumentException("Expanded workbook exceeds 3 MB.");
                    if(keep) bytes.write(buffer,0,n);
                }
                if(keep && parts.put(name,bytes.toByteArray())!=null) throw new IllegalArgumentException("Duplicate workbook part.");
            }
            var sheets=parts.keySet().stream().filter(key->key.startsWith("xl/worksheets/")).toList();
            if(sheets.size()!=1 || !parts.containsKey("[Content_Types].xml") || !parts.containsKey("xl/workbook.xml"))
                throw new IllegalArgumentException("Use a single-sheet XLSX workbook.");
            var workbook=document(parts.get("xl/workbook.xml"));
            if(workbook.getElementsByTagNameNS(XML_NS,"sheet").getLength()!=1) throw new IllegalArgumentException("Use one worksheet.");
            List<String> strings=new ArrayList<>();
            if(parts.containsKey("xl/sharedStrings.xml")) {
                NodeList entries=document(parts.get("xl/sharedStrings.xml")).getElementsByTagNameNS(XML_NS,"si");
                for(int i=0;i<entries.getLength();i++) strings.add(text((Element)entries.item(i),"t"));
            }
            var worksheet=document(parts.get(sheets.getFirst()));
            if(worksheet.getElementsByTagNameNS(XML_NS,"f").getLength()>0) throw new IllegalArgumentException("Replace workbook formulas with values before importing.");
            var nodes=worksheet.getElementsByTagNameNS(XML_NS,"row");
            if(nodes.getLength()>501) throw new IllegalArgumentException("Maximum 500 guests per upload.");
            List<List<String>> rows=new ArrayList<>();
            for(int i=0;i<nodes.getLength();i++) {
                var fields=((Element)nodes.item(i)).getElementsByTagNameNS(XML_NS,"c");
                List<String> row=new ArrayList<>();
                for(int j=0;j<fields.getLength();j++) {
                    Element cell=(Element)fields.item(j);
                    String ref=cell.getAttribute("r");
                    if(!ref.matches("[A-Z]{1,2}[1-9][0-9]{0,6}")) throw new IllegalArgumentException("Invalid workbook cell reference.");
                    int col=0;
                    for(char ch:ref.toCharArray()) {
                        if(ch<'A' || ch>'Z') break;
                        col=26*col+ch-'A'+1;
                    }
                    if(col>40 || col<=row.size()) throw new IllegalArgumentException("Unsupported workbook columns.");
                    while(row.size()<col-1) row.add("");
                    String raw=text(cell,"v");
                    row.add(switch(cell.getAttribute("t")) {
                        case "s" -> strings.get(Integer.parseInt(raw));
                        case "inlineStr" -> text(cell,"t");
                        case "", "n", "str" -> raw;
                        default -> throw new IllegalArgumentException("Use text or numbers in guest data.");
                    });
                }
                if(!rows.isEmpty()) while(row.size()<rows.getFirst().size()) row.add("");
                rows.add(row);
            }
            return rows;
        } catch(IllegalArgumentException ex) {throw ex;}
        catch(Exception ex) {throw new IllegalArgumentException("Invalid or unsupported XLSX workbook.");}
    }
    private static Document document(byte[] xml) throws Exception {
        var factory=DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setXIncludeAware(false); factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }
    private static String text(Element element,String tag) {
        StringBuilder value=new StringBuilder();
        var nodes=element.getElementsByTagNameNS(XML_NS,tag);
        for(int i=0;i<nodes.getLength();i++) value.append(nodes.item(i).getTextContent());
        return value.toString();
    }
}
