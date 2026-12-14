package com.assignment.chamnongdai.service;
import java.io.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GuestWorkbookTest {
    @Test void excelRoundTripPreservesTextAndHeadcounts() throws IOException {
        var out=new ByteArrayOutputStream();
        WorkbookExport.write(out,List.of(new WorkbookExport.Sheet("Guests",List.of("name","phone","side","invited"),
                List.of(List.of("=សុខ","00123","GROOM",2)))));
        assertEquals(List.of(List.of("name","phone","side","invited"),List.of("=សុខ","00123","GROOM","2")),GuestWorkbook.read(out.toByteArray()));
        assertEquals("\"'=សុខ\"",GuestTransferService.csv("=សុខ"));
    }
    @Test void refusesNonWorkbookInput() {
        assertThrows(IllegalArgumentException.class,()->GuestWorkbook.read(new byte[0]));
    }
    @Test void limitsRowsExpandedBytesAndRequiresValuesOnly() throws IOException {
        var rows=new java.util.ArrayList<List<String>>();
        for(int i=0;i<501;i++) rows.add(List.of("Guest "+i,"SHARED"));
        var original=new ByteArrayOutputStream();
        WorkbookExport.write(original,List.of(new WorkbookExport.Sheet("Guests",List.of("name","side"),rows)));
        assertThrows(IllegalArgumentException.class,()->GuestWorkbook.read(original.toByteArray()));
        for(boolean formula:new boolean[]{false,true}){
            var one=new ByteArrayOutputStream();
            WorkbookExport.write(one,List.of(new WorkbookExport.Sheet("Guests",List.of("name","side"),List.of(List.of("Guest","SHARED")))));
            var modified=new ByteArrayOutputStream();
            try(var source=new java.util.zip.ZipInputStream(new ByteArrayInputStream(one.toByteArray()));
                var zip=new java.util.zip.ZipOutputStream(modified)){
                java.util.zip.ZipEntry part;
                while((part=source.getNextEntry())!=null){
                    zip.putNextEntry(new java.util.zip.ZipEntry(part.getName()));
                    byte[] data=source.readAllBytes();
                    if(formula && part.getName().equals("xl/worksheets/sheet1.xml"))
                        data=new String(data,java.nio.charset.StandardCharsets.UTF_8).replaceFirst("</c>","<f>SUM(1,1)</f></c>").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    zip.write(data);zip.closeEntry();
                }
                if(!formula){zip.putNextEntry(new java.util.zip.ZipEntry("padding"));zip.write(new byte[3_000_001]);zip.closeEntry();}
            }
            var invalid=assertThrows(IllegalArgumentException.class,()->GuestWorkbook.read(modified.toByteArray()));
            assertTrue(invalid.getMessage().contains(formula?"formulas":"3 MB"));
        }
    }
}
