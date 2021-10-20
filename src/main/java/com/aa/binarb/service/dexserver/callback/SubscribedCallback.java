package com.aa.binarb.service.dexserver.callback;

import java.util.Set;

public interface SubscribedCallback {
    void onSubscribed(Set<String> subscribed);
}
