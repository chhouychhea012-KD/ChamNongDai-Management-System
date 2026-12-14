package com.assignment.chamnongdai.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class ReportPdf {
    private final Path executable;
    private final Semaphore slots=new Semaphore(2);

    public ReportPdf(@Value("${app.pdf.chromium:}") String configured){
        var paths=new ArrayList<Path>();
        if(!configured.isBlank())paths.add(Path.of(configured));
        else{
            paths.add(Path.of("/usr/bin/chromium"));paths.add(Path.of("/usr/bin/google-chrome"));
            for(String folder:List.of("ProgramFiles","ProgramFiles(x86)")){
                String root=System.getenv(folder);
                if(root!=null){paths.add(Path.of(root,"Google/Chrome/Application/chrome.exe"));paths.add(Path.of(root,"Microsoft/Edge/Application/msedge.exe"));}
            }
        }
        executable=paths.stream().filter(p->p.isAbsolute() && Files.isRegularFile(p) && Files.isExecutable(p)).findFirst().orElse(null);
    }

    public boolean available(){return executable!=null;}

    public byte[] render(String eventName,GiftBookService.Report report)throws IOException {
        return render(eventName,report,"All gifts");
    }

    public byte[] render(String eventName,GiftBookService.Report report,String filterDescription)throws IOException {
        if(!available())throw new IllegalArgumentException("This server requires a configured Chromium executable for PDF downloads.");
        if(report.gifts().size()>2500)throw new IllegalArgumentException("PDF downloads support up to 2,500 gifts per report. Use the workbook for larger events.");
        return renderHtml(html(eventName,report,filterDescription));
    }

    public byte[] invoice(java.util.Map<String,Object> invoice) throws IOException {
        var content=new StringBuilder("<!doctype html><html lang='en'><head><meta charset='UTF-8'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; style-src 'unsafe-inline'; font-src data:\"><title>Invoice</title></head><body><h1>Invoice INV-");
        content.append(escape(invoice.get("id"))).append("</h1><h2>").append(escape(invoice.get("name"))).append("</h2><dl>");
        content.append("<dt>Plan version</dt><dd>v").append(escape(invoice.get("plan_id"))).append("</dd>");
        for(String field:List.of("created_at","code","period","details","currency","subtotal","total","status","effective_at","due_at","payment_reference","paid_at"))
            if(invoice.get(field)!=null)content.append("<dt>").append(field.replace('_',' ')).append("</dt><dd>").append(escape(invoice.get(field))).append("</dd>");
        return renderHtml(content.append("</dl></body></html>").toString());
    }

    public byte[] receipt(java.util.Map<String,Object> snapshot,String paper) throws IOException {
        return renderHtml(receiptHtml(snapshot,paper));
    }

    static String receiptHtml(java.util.Map<String,Object> receipt,String paper){
        Rules.choice(paper,"A4","A5","58mm","80mm");
        boolean thermal=paper.endsWith("mm");
        String size=thermal?paper+" 180mm":paper;
        String margin=thermal?"3mm":"15mm";
        String stationery = switch (String.valueOf(receipt.get("stationery"))) {
            case "ruled" -> "article{border-block:3px double #444;padding-block:2mm}";
            case "compact" -> "body{line-height:1.25}p,h1,h2{margin:.24em 0}";
            default -> "";
        };
        var html=new StringBuilder("""
                <!doctype html><html lang="km"><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy"
                content="default-src 'none'; style-src 'unsafe-inline'; font-src data:">
                <title>Gift acknowledgment</title><style>
                @page{size:%s;margin:%s}body{font-size:%s;line-height:1.45;color:#181818;margin:0}
                article{max-width:135mm;margin:auto;overflow-wrap:anywhere}h1{font-size:1.35em}h2{font-size:1.15em}
                p,h1,h2{margin:.45em 0}hr{border:0;border-top:1px solid #555}.amount{break-inside:avoid}
                %s</style></head><body><article><h1>បង្កាន់ដៃចំណងដៃ<br>Gift acknowledgment</h1>
                """.formatted(size,margin,thermal?"9pt":"12pt",stationery));
        html.append("<h2>").append(escape(receipt.get("event_name"))).append("</h2>");
        if(receipt.get("hosts_at_receipt")!=null) html.append("<p>").append(escape(receipt.get("hosts_at_receipt"))).append("</p>");
        html.append("<p>Receipt ")
            .append(escape(receipt.get("receipt_code")==null?receipt.get("event_id")+"-"+receipt.get("gift_id"):receipt.get("receipt_code")))
            .append(" · v").append(escape(receipt.get("version"))).append("</p>");
        if(Boolean.TRUE.equals(receipt.get("superseded")))html.append("<p><strong>បានជំនួស · Superseded copy</strong></p>");
        html.append("<p>").append(escape(receipt.get("recorded_at"))).append("</p><p>អ្នកផ្តល់ · Giver<br><strong>")
            .append(escape(receipt.get("giver"))).append("</strong></p><hr>");
        amountBlock(html,"បានបញ្ជាក់ · Confirmed",receipt.get("usd"),receipt.get("khr"));
        if(positive(receipt.get("pending_usd")) || positive(receipt.get("pending_khr")))
            amountBlock(html,"រង់ចាំការផ្ទៀងផ្ទាត់ · Awaiting verification",receipt.get("pending_usd"),receipt.get("pending_khr"));
        if(!escape(receipt.get("items")).isBlank())
            html.append("<p>អំណោយ · Items<br>").append(escape(receipt.get("items"))).append("</p>");
        if(receipt.get("station_name_at_receipt")!=null){
            html.append("<p>បញ្ជរ · Station<br>");
            if(receipt.get("station_code_at_receipt")!=null)html.append(escape(receipt.get("station_code_at_receipt"))).append(" · ");
            html.append(escape(receipt.get("station_name_at_receipt"))).append("</p>");
        }
        html.append("<p>អ្នកទទួល · Cashier<br>").append(escape(receipt.get("cashier"))).append("</p>");
        return html.append("<hr><p>សូមអរគុណ · Thank you for celebrating with us.</p></article></body></html>").toString();
    }

    private static void amountBlock(StringBuilder html,String label,Object usd,Object khr){
        html.append("<div class='amount'><h2>").append(label).append("</h2><p>USD ").append(escape(usd))
            .append("<br>KHR ").append(escape(khr)).append("</p></div>");
    }
    private static boolean positive(Object amount){return new java.math.BigDecimal(amount.toString()).signum()>0;}

    private byte[] renderHtml(String document) throws IOException {
        if(!available()) throw new IllegalArgumentException("PDF downloads require a configured Chromium executable.");
        if(!slots.tryAcquire())throw new IllegalArgumentException("Both PDF renderers are busy. Please try again shortly.");
        Path directory=null;
        Process process=null;
        try{
            directory=Files.createTempDirectory("ceremony-report-");
            Path input=directory.resolve("report.html"),output=directory.resolve("report.pdf");
            try(var font=ReportPdf.class.getResourceAsStream("/static/vendor/fonts/Battambang-Regular.ttf")) {
                if(font==null) throw new IOException("Bundled Khmer font unavailable");
                String data=java.util.Base64.getEncoder().encodeToString(font.readAllBytes());
                String fonts="<style>@font-face{font-family:ReceiptKhmer;src:url(data:font/ttf;base64,"+data+
                    ") format('truetype')}body,table{font-family:Arial,ReceiptKhmer,sans-serif}</style>";
                Files.writeString(input,document.replace("</head>",fonts+"</head>"),StandardCharsets.UTF_8);
            }
            var builder=new ProcessBuilder(executable.toString(),"--headless","--disable-extensions","--disable-background-networking",
                    "--disable-sync","--no-first-run","--no-default-browser-check","--user-data-dir="+directory.resolve("profile"),
                    "--no-pdf-header-footer","--print-to-pdf="+output,input.toUri().toString());
            builder.environment().keySet().removeIf(k->k.startsWith("DB_") || k.startsWith("SUPER_ADMIN_") || k.startsWith("SPRING_") || k.startsWith("APP_") || k.startsWith("MFA_") || k.startsWith("SMTP_"));
            process=builder.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!process.waitFor(40,TimeUnit.SECONDS) || process.exitValue()!=0 || !Files.isRegularFile(output))
                throw new IOException("PDF rendering did not complete.");
            byte[] documentBytes = Files.readAllBytes(output);
            int trailerStart = Math.max(0, documentBytes.length - 64);
            String trailer = new String(documentBytes, trailerStart, documentBytes.length - trailerStart, StandardCharsets.US_ASCII);
            if (documentBytes.length < 8 || !new String(documentBytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")
                    || !trailer.stripTrailing().endsWith("%%EOF")) {
                throw new IOException("PDF rendering produced an incomplete document.");
            }
            return documentBytes;
        }catch(InterruptedException interrupted){
            Thread.currentThread().interrupt();throw new IOException("PDF rendering was interrupted.",interrupted);
        }finally{
            try{
                if(process!=null && process.isAlive()){process.descendants().forEach(ProcessHandle::destroyForcibly);process.destroyForcibly();}
                if(directory!=null){
                    try(var files=Files.walk(directory)){
                        for(Path path:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
                    }
                }
            }finally{slots.release();}
        }
    }

    private static String html(String eventName,GiftBookService.Report report,String filterDescription){
        var html=new StringBuilder("""
                <!doctype html><html lang="en"><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; font-src data:">
                <style>@page{size:A4;margin:16mm;@bottom-right{content:counter(page) " / " counter(pages)}}
                body{font:11pt Arial,"Noto Sans Khmer","Khmer UI",sans-serif;color:#17212b}h1{font-size:19pt}
                table{width:100%;border-collapse:collapse}th,td{text-align:left;border-bottom:1px solid #ccc;padding:1.6mm;overflow-wrap:anywhere}
                tr{break-inside:avoid}thead{display:table-header-group}</style><title>Gift book</title></head><body>
                <h1>សៀវភៅចំណងដៃ · Gift book</h1><h2>
                """).append(escape(eventName)).append("</h2><p>").append(escape(filterDescription)).append("</p><p>Confirmed USD ").append(report.totals().get("usd"))
                .append(" · KHR ").append(report.totals().get("khr")).append(" · USD equivalent ").append(report.totals().get("equivalent"))
                .append("</p><p>Generated ").append(java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh")))
                .append("</p><table><thead><tr><th>Gift</th><th>Guest</th><th>Side</th><th>USD</th><th>KHR</th><th>Pending lines</th><th>Items</th></tr></thead><tbody>");
        for(var g:report.gifts()){
            html.append("<tr>");
            for(var column:List.of("id","giver_name","side","usd","khr","pending","items"))
                html.append("<td>").append(escape(g.get(column))).append("</td>");
            html.append("</tr>");
        }
        return html.append("</tbody></table></body></html>").toString();
    }

    private static String escape(Object value){return HtmlUtils.htmlEscape(value==null?"":value.toString(),"UTF-8");}
}

