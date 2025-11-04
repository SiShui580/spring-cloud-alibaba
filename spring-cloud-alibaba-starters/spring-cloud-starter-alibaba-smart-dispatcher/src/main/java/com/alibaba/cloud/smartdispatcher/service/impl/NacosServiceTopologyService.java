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

package com.alibaba.cloud.smartdispatcher.service.impl;

import com.alibaba.cloud.smartdispatcher.model.ServiceInstance;
import com.alibaba.cloud.smartdispatcher.model.ServiceTopology;
import com.alibaba.cloud.smartdispatcher.service.ServiceTopologyService;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import com.alibaba.nacos.api.naming.pojo.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.alibaba.nacos.NacosDiscoveryProperties;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Nacos implementation of ServiceTopologyService.
 *
 * @author yourname
 */
@Service
public class NacosServiceTopologyService implements ServiceTopologyService {

    @Autowired
    private NacosDiscoveryProperties nacosDiscoveryProperties;

    private final Map<String, List<ServiceInstance>> serviceInstancesCache = new ConcurrentHashMap<>();
    private ServiceTopology serviceTopologyCache;

    @Override
    public List<String> getServices() {
        try {
            NamingService namingService = nacosDiscoveryProperties.namingServiceInstance();
            return namingService.getServicesOfServer(1, Integer.MAX_VALUE).getData();
        } catch (Exception e) {
            throw new RuntimeException("Failed to get services from Nacos", e);
        }
    }

    @Override
    public List<ServiceInstance> getServiceInstances(String serviceName) {
        if (serviceInstancesCache.containsKey(serviceName)) {
            return serviceInstancesCache.get(serviceName);
        }

        try {
            NamingService namingService = nacosDiscoveryProperties.namingServiceInstance();
            List<Instance> instances = namingService.selectInstances(serviceName, true);
            List<ServiceInstance> serviceInstances = convertToServiceInstances(instances);
            serviceInstancesCache.put(serviceName, serviceInstances);
            return serviceInstances;
        } catch (Exception e) {
            throw new RuntimeException("Failed to get service instances from Nacos", e);
        }
    }

    @Override
    public ServiceTopology getServiceTopology() {
        if (serviceTopologyCache != null) {
            return serviceTopologyCache;
        }

        try {
            NamingService namingService = nacosDiscoveryProperties.namingServiceInstance();
            List<String> services = namingService.getServicesOfServer(1, Integer.MAX_VALUE).getData();
            ServiceTopology topology = new ServiceTopology();

            for (String serviceName : services) {
                List<Instance> instances = namingService.selectInstances(serviceName, true);
                List<ServiceInstance> serviceInstances = convertToServiceInstances(instances);
                topology.addService(serviceName, serviceInstances);
            }

            serviceTopologyCache = topology;
            return topology;
        } catch (Exception e) {
            throw new RuntimeException("Failed to get service topology from Nacos", e);
        }
    }

    @Override
    public void refreshTopology() {
        serviceInstancesCache.clear();
        serviceTopologyCache = null;
    }

    private List<ServiceInstance> convertToServiceInstances(List<Instance> instances) {
        List<ServiceInstance> serviceInstances = new ArrayList<>();
        for (Instance instance : instances) {
            ServiceInstance serviceInstance = new ServiceInstance();
            serviceInstance.setServiceName(instance.getServiceName());
            serviceInstance.setIp(instance.getIp());
            serviceInstance.setPort(instance.getPort());
            serviceInstance.setWeight(instance.getWeight());
            serviceInstance.setHealthy(instance.isHealthy());
            serviceInstance.setClusterName(instance.getClusterName());
            serviceInstance.setMetadata(instance.getMetadata());
            serviceInstances.add(serviceInstance);
        }
        return serviceInstances;
    }
}