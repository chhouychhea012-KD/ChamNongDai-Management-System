package com.assignment.chamnongdai.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class ReportExportTest {
    @Test void amountIsNumericAndUntrustedKhmerTextIsLiteral()throws Exception{
        var data=new ByteArrayOutputStream();
        WorkbookExport.write(data,List.of(new WorkbookExport.Sheet("Gift book",List.of("Guest","USD"),
                List.of(List.of("=សុខ & family",new BigDecimal("5.25"))))));
        try(var zip=new ZipInputStream(new ByteArrayInputStream(data.toByteArray()))){
            assertEquals("xl/worksheets/sheet1.xml",zip.getNextEntry().getName());
            var document=DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
                    new ByteArrayInputStream(zip.readAllBytes()));
            assertEquals("=សុខ & family",document.getElementsByTagName("t").item(2).getTextContent());
            assertEquals("5.25",document.getElementsByTagName("v").item(0).getTextContent());
            assertEquals(0,document.getElementsByTagName("f").getLength());
        }
    }

    private static Map<String,Object> receipt(){
        return Map.ofEntries(Map.entry("event_name","Ceremony"),Map.entry("event_id",1),Map.entry("gift_id",2),
                Map.entry("version",1),Map.entry("superseded",true),Map.entry("giver","សុខ <guest>"),
                Map.entry("usd",new BigDecimal("5.25")),Map.entry("khr",40000),Map.entry("pending_usd",10),
                Map.entry("pending_khr",0),Map.entry("items","Flowers"),Map.entry("cashier","Jane"),
                Map.entry("station_name_at_receipt","Front"),Map.entry("internal_note","private history"));
    }

    @Test void receiptUsesOnlyScopedFieldsAndSupportedSizes(){
        for(String size:List.of("A4","A5","58mm","80mm")){
            String html=ReportPdf.receiptHtml(receipt(),size);
            assertTrue(html.contains("size:"+size));
            assertTrue(html.contains("Receipt 1-2 · v1"));
            assertTrue(html.contains("សុខ &lt;guest&gt;"));
            assertTrue(html.contains("Superseded copy"));
            assertTrue(html.contains("Awaiting verification"));
            assertTrue(html.contains("USD 5.25"));
            assertTrue(html.contains("KHR 40000"));
            assertFalse(html.contains("private history"));
        }
        assertThrows(IllegalArgumentException.class,()->ReportPdf.receiptHtml(receipt(),"Letter"));
    }

    @Test
    @EnabledIfEnvironmentVariable(named="RUN_PDF_TESTS",matches="true")
    void thermalAndOfficePaperRenderWithRequestedMediaBoxes()throws Exception{
        var renderer=new ReportPdf(System.getenv().getOrDefault("APP_PDF_CHROMIUM",""));
        var widths=Map.of("A4",595,"A5",420,"58mm",164,"80mm",227);
        for(var size:widths.entrySet()){
            byte[] pdf=renderer.receipt(receipt(),size.getKey());
            String syntax=new String(pdf,StandardCharsets.ISO_8859_1);
            assertTrue(syntax.startsWith("%PDF-"));
            var box=java.util.regex.Pattern.compile("/MediaBox\\s*\\[0 0 ([0-9.]+) ").matcher(syntax);
            assertTrue(box.find(),size.getKey());
            assertEquals(size.getValue().doubleValue(),Double.parseDouble(box.group(1)),2.0,size.getKey());
            assertTrue(syntax.contains("/FontFile2"),"Embedded receipt font");
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named="RUN_PDF_TESTS",matches="true")
    void configuredChromiumGeneratesPortableDocument()throws Exception{
        var renderer=new ReportPdf(System.getenv().getOrDefault("APP_PDF_CHROMIUM",""));
        assertTrue(renderer.available());
        var row=Map.<String,Object>of("id",1,"giver_name","សុខ <guest>","side","SHARED","usd",5,"khr",0,"pending",0,"items","");
        var report=new GiftBookService.Report(Map.of("usd",5,"khr",0,"equivalent",5),List.of(),List.of(row));
        byte[] pdf=renderer.render("Ceremony <មង្គលការ>",report);
        assertTrue(pdf.length>1000);
        assertEquals("%PDF-",new String(pdf,0,5,StandardCharsets.US_ASCII));
    }
}
