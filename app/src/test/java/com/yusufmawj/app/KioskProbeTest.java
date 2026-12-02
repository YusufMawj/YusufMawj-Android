package com.yusufmawj.app;

import java.io.File;
import java.io.FileWriter;
import org.junit.Test;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.kiosk.KioskExtractor;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;

/** Network probe, never fails: records what each YouTube kiosk really returns. */
public class KioskProbeTest {
    @Test
    public void probeKiosks() throws Exception {
        StringBuilder out = new StringBuilder();
        try {
            NewPipe.init(new AppDownloader(), new Localization("en", "US"), new ContentCountry("US"));
            out.append("available=").append(ServiceList.YouTube.getKioskList().getAvailableKiosks()).append('\n');
            for (String id : ServiceList.YouTube.getKioskList().getAvailableKiosks()) {
                try {
                    KioskExtractor<?> ke = ServiceList.YouTube.getKioskList().getExtractorById(id, null);
                    ke.fetchPage();
                    int n = ke.getInitialPage().getItems().size();
                    out.append("KIOSK ").append(id).append(" name=").append(ke.getName()).append(" items=").append(n);
                    int k = 0;
                    for (InfoItem it : ke.getInitialPage().getItems()) {
                        if (k++ < 2) out.append(" | ").append(it.getName());
                    }
                    out.append('\n');
                } catch (Throwable e) {
                    out.append("KIOSK ").append(id).append(" failed: ").append(e).append('\n');
                }
            }
        } catch (Throwable e) {
            out.append("kiosk probe failed: ").append(e).append('\n');
        }
        File f = new File("build/probe_kiosk.txt");
        f.getParentFile().mkdirs();
        try (FileWriter w = new FileWriter(f)) {
            w.write(out.toString());
        }
    }
}
