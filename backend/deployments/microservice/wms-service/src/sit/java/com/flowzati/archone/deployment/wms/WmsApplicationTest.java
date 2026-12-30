package com.flowzati.archone.deployment.wms;

import com.flowzati.archone.deployment.testsupport.IsolatedServiceStartup;
import java.util.List;

class WmsApplicationTest extends IsolatedServiceStartup {
    @Override
    protected Class<?> application() {
        return WmsApplication.class;
    }

    @Override
    protected String businessPackage() {
        return "com.flowzati.archone.outbound";
    }

    @Override
    protected List<String> hostedPackages() {
        return List.of("com.flowzati.archone.outbound", "com.flowzati.archone.inbound");
    }
}
