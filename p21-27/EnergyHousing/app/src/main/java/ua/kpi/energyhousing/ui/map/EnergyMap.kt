package ua.kpi.energyhousing.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.infowindow.InfoWindow
import ua.kpi.energyhousing.core.geo.ComplexObjects
import ua.kpi.energyhousing.core.geo.EnergyObject
import ua.kpi.energyhousing.core.geo.LatLon
import ua.kpi.energyhousing.core.geo.ObjectStatus
import ua.kpi.energyhousing.core.geo.ObjectType
import ua.kpi.energyhousing.core.geo.SitePlan
import java.io.File

/** Перетворення нашої точки в GeoPoint osmdroid (аналог LatLng у Google Maps). */
fun LatLon.toGeo() = GeoPoint(lat, lon)

/** Колір маркера за типом об'єкта. */
fun ObjectType.colorArgb(): Int = when (this) {
    ObjectType.SOLAR -> 0xFFFFA000.toInt()
    ObjectType.WIND -> 0xFF26A69A.toInt()
    ObjectType.HEAT_POINT -> 0xFFE64A19.toInt()
    ObjectType.HEAT_PUMP -> 0xFF8E24AA.toInt()
    ObjectType.SUBSTATION -> 0xFF455A64.toInt()
    ObjectType.BATTERY -> 0xFF2E7D32.toInt()
    ObjectType.EV_CHARGER -> 0xFF0277BD.toInt()
    ObjectType.LIGHTING -> 0xFFF9A825.toInt()
}

/**
 * Мапа енергетичних об'єктів на основі osmdroid (OpenStreetMap). На відміну від Google Maps
 * не потребує API-ключа і облікового запису Google Cloud – тайли беруться з серверів OSM.
 * Без інтернету замість тайлів видно світлу «паперову» підкладку зі схемою території комплексу.
 *
 * Компонент «тупий»: усе, що показується (маркери, виділення, позиція користувача, фокус),
 * приходить параметрами зі стану ViewModel, а натискання повертаються через onMarkerClick.
 * Так мапа і список синхронізуються через один спільний стан selectedId.
 *
 * @param focus точка, до якої мапа плавно переміщується, коли значення змінюється
 * @param showInfoFor id об'єкта, для якого відкрити спливаюче вікно (InfoWindow)
 */
@Composable
fun EnergyMap(
    objects: List<EnergyObject>,
    modifier: Modifier = Modifier,
    selectedId: Int? = null,
    user: LatLon? = null,
    userAccuracyM: Float = 0f,
    focus: LatLon? = null,
    zoom: Double = 17.3,
    showInfoFor: Int? = null,
    onMarkerClick: (EnergyObject) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { MapStateHolder() }

    AndroidView(
        modifier = modifier,
        factory = { ctx -> createMapView(ctx, zoom).also { holder.map = it } },
        update = { map ->
            holder.onMarkerClick = onMarkerClick
            InfoWindow.closeAllInfoWindowsOn(map)
            map.overlays.removeAll { it is Marker || it is Polygon && it.id == USER_ACCURACY }
            // Маркери об'єктів: колір – тип, червона рамка – аварія, збільшений із жовтим кільцем – вибраний
            objects.forEach { o ->
                val selected = o.id == selectedId
                val marker = Marker(map).apply {
                    id = "obj-${o.id}"
                    position = o.location.toGeo()
                    title = o.name
                    snippet = "${o.type.title} · ${o.status.title} · ${o.powerKw} кВт"
                    subDescription = o.description
                    icon = markerIcon(context, o, selected)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setOnMarkerClickListener { _, _ -> holder.onMarkerClick(o); true }
                }
                map.overlays.add(marker)
                if (o.id == showInfoFor) marker.showInfoWindow()
            }
            // Позиція користувача: синя точка і коло точності
            user?.let { u ->
                if (userAccuracyM > 0) map.overlays.add(Polygon(map).apply {
                    id = USER_ACCURACY
                    points = Polygon.pointsAsCircle(u.toGeo(), userAccuracyM.toDouble() * 3)
                    fillPaint.color = 0x332196F3; outlinePaint.color = 0x882196F3.toInt(); outlinePaint.strokeWidth = 2f
                    setOnClickListener { _, _, _ -> false }
                })
                map.overlays.add(Marker(map).apply {
                    id = "user"
                    position = u.toGeo()
                    title = "Ви тут"
                    icon = userIcon(context)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    setOnMarkerClickListener { _, _ -> true }
                })
            }
            // Плавний перехід до нового фокуса (лише коли він змінився)
            if (focus != null && focus != holder.lastFocus) {
                holder.lastFocus = focus
                map.controller.animateTo(focus.toGeo(), map.zoomLevelDouble.coerceAtLeast(zoom), 600L)
            }
            map.invalidate()
        },
    )

    // MapView має власний життєвий цикл: передаємо йому onResume/onPause екрана
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> holder.map?.onResume()
                Lifecycle.Event.ON_PAUSE -> holder.map?.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); holder.map?.onDetach() }
    }
}

private const val USER_ACCURACY = "user-accuracy"

private class MapStateHolder {
    var map: MapView? = null
    var lastFocus: LatLon? = null
    var onMarkerClick: (EnergyObject) -> Unit = {}
}

/** Створює і налаштовує MapView: джерело тайлів, кеш, жести, підкладка і схема території. */
private fun createMapView(ctx: Context, zoom: Double): MapView {
    Configuration.getInstance().apply {
        userAgentValue = ctx.packageName // вимога політики використання тайлів OSM
        osmdroidBasePath = File(ctx.cacheDir, "osmdroid")
        osmdroidTileCache = File(ctx.cacheDir, "osmdroid/tiles")
    }
    return MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        minZoomLevel = 12.0
        maxZoomLevel = 20.0
        controller.setZoom(zoom)
        controller.setCenter(ComplexObjects.center.toGeo())
        // «Паперова» підкладка, поки тайли вантажаться або немає мережі
        overlayManager.tilesOverlay.loadingBackgroundColor = 0xFFF3F1E8.toInt()
        overlayManager.tilesOverlay.loadingLineColor = 0xFFE6E2D3.toInt()
        // Схема території: дороги, паркінг, сквер, будинки
        SitePlan.roads.forEach { road ->
            overlays.add(Polyline(this).apply {
                setPoints(road.map { it.toGeo() })
                outlinePaint.color = AColor.WHITE; outlinePaint.strokeWidth = 18f
                setOnClickListener { _, _, _ -> false }
            })
        }
        SitePlan.areas.forEach { area ->
            overlays.add(Polygon(this).apply {
                points = area.points.map { it.toGeo() }
                title = area.name
                val (fill, stroke) = when (area.kind) {
                    SitePlan.Kind.BUILDING -> 0xFFD7CCC8.toInt() to 0xFF8D6E63.toInt()
                    SitePlan.Kind.PARKING -> 0xFFE0E0E0.toInt() to 0xFF9E9E9E.toInt()
                    SitePlan.Kind.GREEN -> 0xFFC8E6C9.toInt() to 0xFF81C784.toInt()
                }
                fillPaint.color = fill; outlinePaint.color = stroke; outlinePaint.strokeWidth = 3f
                setOnClickListener { _, _, _ -> false }
            })
        }
        overlays.add(ScaleBarOverlay(this).apply { setAlignBottom(true); setScaleBarOffset(20, 20) })
        overlays.add(CopyrightOverlay(ctx).apply { setTextSize(9) })
    }
}

/** Іконка маркера: коло кольору типу з підписом-скороченням. */
private fun markerIcon(ctx: Context, o: EnergyObject, selected: Boolean): BitmapDrawable {
    val d = ctx.resources.displayMetrics.density
    val r = (if (selected) 17 else 12) * d
    val size = (r * 2 + 8 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size / 2f
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    if (selected) { p.color = 0xFFFFEB3B.toInt(); c.drawCircle(cx, cx, r + 4 * d, p) }
    p.color = o.type.colorArgb()
    c.drawCircle(cx, cx, r, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d
    p.color = when (o.status) { ObjectStatus.FAULT -> 0xFFD50000.toInt(); ObjectStatus.WORKING -> AColor.WHITE; else -> 0xFF757575.toInt() }
    c.drawCircle(cx, cx, r, p)
    p.style = Paint.Style.FILL; p.color = AColor.WHITE; p.textAlign = Paint.Align.CENTER
    p.typeface = Typeface.DEFAULT_BOLD; p.textSize = (if (selected) 10f else 7.5f) * d
    c.drawText(o.type.short, cx, cx + p.textSize / 3, p)
    return BitmapDrawable(ctx.resources, bmp)
}

private fun userIcon(ctx: Context): BitmapDrawable {
    val d = ctx.resources.displayMetrics.density
    val size = (22 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = AColor.WHITE; c.drawCircle(size / 2f, size / 2f, size / 2f, p)
    p.color = 0xFF1E88E5.toInt(); c.drawCircle(size / 2f, size / 2f, size / 2f - 3 * d, p)
    return BitmapDrawable(ctx.resources, bmp)
}
