package com.assignment.chamnongdai.service;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/** A small OOXML writer for plain tabular exports. User strings are always inline text cells. */
public final class WorkbookExport {
    private static final String MAIN="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String OFFICE_REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PACKAGE_REL="http://schemas.openxmlformats.org/package/2006/relationships";

    public record Sheet(String name,List<String> headers,Iterable<? extends List<?>> rows) {
        public Sheet {
            if(name==null || !name.matches("[A-Za-z0-9 _-]{1,31}") || headers.isEmpty() || headers.size()>26)
                throw new IllegalArgumentException("Unsupported workbook layout.");
        }
    }

    private WorkbookExport() {}

    public static byte[] bytes(List<Sheet> sheets) throws IOException {
        var output=new java.io.ByteArrayOutputStream();
        write(output,sheets);
        return output.toByteArray();
    }
    public static void write(OutputStream output,List<Sheet> sheets) throws IOException {
        try(var zip=new ZipOutputStream(output,StandardCharsets.UTF_8)){
            var types=new StringBuilder("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                    .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                    .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                    .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>");
            var workbook=new StringBuilder("<workbook xmlns=\""+MAIN+"\" xmlns:r=\""+OFFICE_REL+"\"><sheets>");
            var rels=new StringBuilder("<Relationships xmlns=\""+PACKAGE_REL+"\">");
            for(int i=0;i<sheets.size();i++){
                int id=i+1;
                String file="worksheets/sheet"+id+".xml";
                types.append("<Override PartName=\"/xl/").append(file).append("\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
                workbook.append("<sheet name=\"").append(sheets.get(i).name()).append("\" sheetId=\"").append(id).append("\" r:id=\"rId").append(id).append("\"/>");
                rels.append("<Relationship Id=\"rId").append(id).append("\" Type=\"").append(OFFICE_REL).append("/worksheet\" Target=\"").append(file).append("\"/>");
                zip.putNextEntry(new ZipEntry("xl/"+file));
                worksheet(zip,sheets.get(i));
                zip.closeEntry();
            }
            entry(zip,"[Content_Types].xml",types.append("</Types>").toString());
            entry(zip,"_rels/.rels","<Relationships xmlns=\""+PACKAGE_REL+"\"><Relationship Id=\"rId1\" Type=\""+OFFICE_REL+"/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            entry(zip,"xl/workbook.xml",workbook.append("</sheets></workbook>").toString());
            entry(zip,"xl/_rels/workbook.xml.rels",rels.append("</Relationships>").toString());
        }catch(XMLStreamException error){throw new IOException("Could not write workbook.",error);}
    }

    private static void entry(ZipOutputStream zip,String name,String xml)throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void worksheet(OutputStream stream,Sheet sheet)throws XMLStreamException,IOException {
        XMLStreamWriter xml=XMLOutputFactory.newFactory().createXMLStreamWriter(stream,"UTF-8");
        xml.writeStartElement("worksheet");xml.writeDefaultNamespace(MAIN);
        xml.writeStartElement("sheetViews");xml.writeStartElement("sheetView");xml.writeAttribute("workbookViewId","0");
        xml.writeEmptyElement("pane");xml.writeAttribute("ySplit","1");xml.writeAttribute("topLeftCell","A2");
        xml.writeAttribute("activePane","bottomLeft");xml.writeAttribute("state","frozen");
        xml.writeEndElement();xml.writeEndElement();xml.writeStartElement("sheetData");
        int row=1;
        row(xml,row,sheet.headers());
        for(var values:sheet.rows()){
            if(row>=1048576)throw new IOException("Export exceeds Excel's worksheet row limit.");
            row(xml,++row,values);
        }
        xml.writeEndElement();xml.writeEmptyElement("autoFilter");
        xml.writeAttribute("ref","A1:"+(char)('A'+sheet.headers().size()-1)+row);
        xml.writeEndElement();xml.flush();
    }

    private static void row(XMLStreamWriter xml,int index,List<?> values)throws XMLStreamException {
        xml.writeStartElement("row");xml.writeAttribute("r",Integer.toString(index));
        for(int i=0;i<values.size();i++){
            Object value=values.get(i);
            xml.writeStartElement("c");xml.writeAttribute("r",""+(char)('A'+i)+index);
            if(value instanceof Number n){
                xml.writeStartElement("v");xml.writeCharacters(n instanceof BigDecimal d?d.toPlainString():n.toString());xml.writeEndElement();
            }else{
                xml.writeAttribute("t","inlineStr");xml.writeStartElement("is");xml.writeStartElement("t");
                xml.writeAttribute("xml","http://www.w3.org/XML/1998/namespace","space","preserve");
                String text=value==null?"":value.toString();
                xml.writeCharacters(text.replaceAll("[^\\x{9}\\x{A}\\x{D}\\x{20}-\\x{D7FF}\\x{E000}-\\x{FFFD}\\x{10000}-\\x{10FFFF}]",""));
                xml.writeEndElement();xml.writeEndElement();
            }
            xml.writeEndElement();
        }
        xml.writeEndElement();
    }
}
