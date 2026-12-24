// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.navigation

import kotlinx.serialization.Serializable

/*
 * Trasy nawigacji (type-safe Navigation Compose).
 */

@Serializable
data object ItemsRoute

@Serializable
data class LabRoute(val parentId: String? = null)

@Serializable
data object LocationsRoute

@Serializable
data object ScannerRoute

@Serializable
data object SettingsRoute

/** Szczegóły przedmiotu, pudełka lub lokalizacji. */
@Serializable
data class EntityDetailRoute(val id: String)

/**
 * Dodawanie (id = null) lub edycja (id != null) przedmiotu/pudełka/lokalizacji.
 * parentId – gdzie ma leżeć nowy przedmiot; location – nowa lokalizacja.
 */
@Serializable
data class EntityEditRoute(
    val id: String? = null,
    val parentId: String? = null,
    val location: Boolean = false,
    val candidate: String? = null,
)

/** Administracja serwera HomeBox (po ponownym podaniu hasła). */
@Serializable
data object AdminRoute

/** Jedna sekcja administracji – nazwa z [pl.homebox.client.ui.admin.AdminSection]. */
@Serializable
data class AdminSectionRoute(val section: String)

/**
 * Konserwacja: dziennik jednego obiektu ([entityId] != null) albo
 * zaplanowane terminy w całej kolekcji ([entityId] == null).
 */
@Serializable
data class MaintenanceRoute(val entityId: String? = null, val name: String? = null)
