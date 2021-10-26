package com.aa.binarb.service.dexserver.api;

import java.util.List;

public interface SubscribedCallback {
    void onSubscribed(List<Pair> subscribed);
}
