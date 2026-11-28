package com.qintianhong.governance.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.qintianhong.governance.async.AsyncTaskStatus;

class JsonCodecTest {

    @Test
    void roundTripKeepsFields() {
        Demo demo = new Demo();
        demo.setStatus(AsyncTaskStatus.FAILED);
        demo.setRetryCount(2);
        demo.setExtra(Map.of("k", "v"));

        Demo back = JsonCodec.fromJson(JsonCodec.toJson(demo), Demo.class);
        assertEquals(AsyncTaskStatus.FAILED, back.getStatus());
        assertEquals(2, back.getRetryCount());
        assertEquals("v", back.getExtra().get("k"));
    }

    @Test
    void unknownFieldsAreIgnored() {
        Demo demo = JsonCodec.fromJson("{\"retryCount\":1,\"unknown\":\"x\"}", Demo.class);
        assertEquals(1, demo.getRetryCount());
    }

    static class Demo {

        private AsyncTaskStatus status;

        private int retryCount;

        private Map<String, String> extra;

        public AsyncTaskStatus getStatus() {
            return status;
        }

        public void setStatus(AsyncTaskStatus status) {
            this.status = status;
        }

        public int getRetryCount() {
            return retryCount;
        }

        public void setRetryCount(int retryCount) {
            this.retryCount = retryCount;
        }

        public Map<String, String> getExtra() {
            return extra;
        }

        public void setExtra(Map<String, String> extra) {
            this.extra = extra;
        }
    }
}
