/*
 * Copyright 2013-2023 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.alibaba.cloud.smartdispatcher.service;

import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import com.alibaba.cloud.smartdispatcher.model.ServiceTopology;

import java.util.List;

/**
 * Service topology service interface for getting service topology information from Nacos.
 *
 * @author yourname
 */
public interface ServiceTopologyService {

    /**
     * Get all registered services.
     *
     * @return list of service names
     */
    List<String> getServices();

    /**
     * Get all instances of a service.
     *
     * @param serviceName service name
     * @return list of service instances
     */
    List<ServiceInstance> getServiceInstances(String serviceName);

    /**
     * Get the full service topology.
     *
     * @return service topology
     */
    ServiceTopology getServiceTopology();

    /**
     * Refresh the service topology cache.
     */
    void refreshTopology();
}