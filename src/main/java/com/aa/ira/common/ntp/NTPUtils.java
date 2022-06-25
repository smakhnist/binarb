package com.aa.ira.common.ntp;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ntp.NTPUDPClient;
import org.apache.commons.net.ntp.TimeInfo;

import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketException;
import java.util.Arrays;

@Slf4j
public final class NTPUtils
{
    /*
     the list is taken from this location
     https://gist.github.com/mutin-sa/eea1c396b1e610a2da1e5550d94b0453
     */
    public static final String[] NTP_SERVERS = new String[]{
            // google servers below
            "time.google.com", "time2.google.com",
            "216.239.35.0", "216.239.35.4",
            "time3.google.com", "time4.google.com",
            "216.239.35.8", "216.239.35.12",

            // cloud flare
            "time.cloudflare.com",
            "162.159.200.123",

            // microsoft
            "time.windows.com",

            // apple
            "time.apple.com",
            "time1.apple.com",
            "time2.apple.com",

            // hetzner
            "ntp3.hetzner.net",
            "ntp2.hetzner.com",
            "ntp1.hetzner.de",

            // misc servers (suggested by yandex.ru)
            "ntp0.NL.net",
            "clock.isc.org",
            "ntps1-1.cs.tu-berlin.de",
            "ntp2.vniiftri.ru",
            "ntp.ix.ru"};

    public static long getOffset() throws NtpException {
        return getOffset(NTP_SERVERS);
    }

    public static long getOffset(String... ntpSources) throws NtpException {
        TimeInfo timeInfo = getTimeInfo(ntpSources);
        return timeInfo.getOffset();
    }

    public static TimeInfo getTimeInfo(String... ntpSources) throws NtpException {
        NTPUDPClient client = new NTPUDPClient();
        // We want to timeout if a response takes longer than 3 seconds
        client.setDefaultTimeout(3000);
        try {
            client.open();
            for (String source : ntpSources)
            {
                try {
                    InetAddress hostAddr = InetAddress.getByName(source.trim());
                    log.debug("> " + hostAddr.getHostName() + "/" + hostAddr.getHostAddress());
                    TimeInfo timeInfo = client.getTime(hostAddr);
                    timeInfo.computeDetails();
                    if (timeInfo.getOffset() != null){
                        return timeInfo;
                    }
                    else{
                        log.warn("Unexpectedly unable to compute ntp time offset for {}", source);
                    }
                } catch (IOException ioe) {
                    log.warn("Error getting time from {} : {}", source, ioe.getMessage());
                }
            }
        } catch (SocketException e) {
            throw new NtpException("Socket problem - " + e.getMessage(), e);
        }
        finally {
            client.close();
        }
        throw new NtpException("Can't get time from specified sources " + Arrays.toString(ntpSources));
    }
}
