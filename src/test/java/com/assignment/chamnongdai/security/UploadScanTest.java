package com.assignment.chamnongdai.security;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class UploadScanTest {
    @TempDir Path temp;

    @Test void uploadsReachTheControllerOnlyWithAnAcceptableVerdict() throws Exception {
        var request = new MockMultipartHttpServletRequest();
        request.addFile(new MockMultipartFile("file","fixture.txt","text/plain",new byte[]{65}));
        for (int result : new int[]{0,1,2,-1}) {
            var scanner = new UploadScanInterceptor(temp.resolve("scanner").toString()) {
                @Override int scan(MultipartFile file) {
                    assertEquals("fixture.txt",file.getOriginalFilename());
                    return result;
                }
            };
            var response = new MockHttpServletResponse();
            assertEquals(result==0,scanner.preHandle(request,response,new Object()));
            assertEquals(result==0 ? 200 : result==1 ? 422 : 503,response.getStatus());
        }
        var unavailable = new UploadScanInterceptor(temp.resolve("missing-program").toString());
        var response = new MockHttpServletResponse();
        assertFalse(unavailable.preHandle(request,response,new Object()));
        assertEquals(503,response.getStatus());
        assertTrue(new UploadScanInterceptor("").preHandle(request,new MockHttpServletResponse(),new Object()));
    }
}
