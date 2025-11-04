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

package com.alibaba.cloud.smartdispatcher.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Model class for service topology.
 *
 * @author yourname
 */
public class ServiceTopology {

    private Map<String, List<ServiceInstance>> services = new HashMap<>();
    private Map<String, List<String>> dependencies = new HashMap<>();

    /**
     * Add a service and its instances to the topology.
     *
     * @param serviceName service name
     * @param instances list of service instances
     */
    public void addService(String serviceName, List<ServiceInstance> instances) {
        services.put(serviceName, instances);
    }

    /**
     * Add a dependency between two services.
     *
     * @param fromService source service name
     * @param toService target service name
     */
    public void addDependency(String fromService, String toService) {
        dependencies.computeIfAbsent(fromService, k -> new ArrayList<>()).add(toService);
    }

    /**
     * Get all services in the topology.
     *
     * @return map of service names to their instances
     */
    public Map<String, List<ServiceInstance>> getServices() {
        return services;
    }

    /**
     * Get all dependencies in the topology.
     *
     * @return map of source service names to their target services
     */
    public Map<String, List<String>> getDependencies() {
        return dependencies;
    }

    /**
     * Get instances of a specific service.
     *
     * @param serviceName service name
     * @return list of service instances
     */
    public List<ServiceInstance> getServiceInstances(String serviceName) {
        return services.getOrDefault(serviceName, new ArrayList<>());
    }

    /**
     * Get dependencies of a specific service.
     *
     * @param serviceName service name
     * @return list of dependent service names
     */
    public List<String> getDependencies(String serviceName) {
        return dependencies.getOrDefault(serviceName, new ArrayList<>());
    }

    /**
     * Check if a service exists in the topology.
     *
     * @param serviceName service name
     * @return true if the service exists, false otherwise
     */
    public boolean hasService(String serviceName) {
        return services.containsKey(serviceName);
    }
}