package com.propertymanagement.server.web.dto;

/**
 * A single property row — matches the Property interface in the Angular
 * client's ApiService.
 */
public record PropertyResponse(Long id, String name, String address, Integer units, String status) {
}
