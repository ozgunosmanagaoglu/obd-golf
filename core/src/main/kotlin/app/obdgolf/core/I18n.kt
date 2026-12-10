package app.obdgolf.core

import java.io.IOException
import java.util.Locale

/**
 * Languages the app ships. English is the base: every [Str] carries its English text, and a
 * missing translation falls back to it. Plain Kotlin (not Android resources) so the same tables
 * work in the iOS build later and can be checked by unit tests.
 */
enum class Lang(val code: String, val nativeName: String, internal val table: Map<Str, String>) {
    EN("en", "English", emptyMap()),
    TR("tr", "Türkçe", TR_STRINGS),
    DE("de", "Deutsch", DE_STRINGS),
    FR("fr", "Français", FR_STRINGS),
    ES("es", "Español", ES_STRINGS),
    IT("it", "Italiano", IT_STRINGS),
    PT("pt", "Português", PT_STRINGS),
    NL("nl", "Nederlands", NL_STRINGS),
    PL("pl", "Polski", PL_STRINGS),
    CS("cs", "Čeština", CS_STRINGS),
    RU("ru", "Русский", RU_STRINGS),
    UK("uk", "Українська", UK_STRINGS);

    val locale: Locale get() = Locale.forLanguageTag(code)

    companion object {
        /** Picks the language for a phone locale ("pl", "pt-BR", "tr-TR"…); English when we don't have it. */
        fun forLocale(locale: Locale): Lang = fromCode(locale.language) ?: EN

        fun fromCode(code: String?): Lang? = entries.firstOrNull { it.code == code?.lowercase()?.substringBefore('-') }
    }
}

/** A text to show: either a translatable key with arguments, or raw text (from Android, a device name…). */
sealed interface Msg {
    data class Key(val key: Str, val args: List<Any> = emptyList()) : Msg
    data class Raw(val text: String) : Msg

    companion object {
        fun of(key: Str, vararg args: Any): Msg = Key(key, args.toList())
    }
}

/** An I/O error whose message the UI shows in the user's language. */
open class LocalizedIOException(val msg: Msg, cause: Throwable? = null) : IOException(Strings(Lang.EN).of(msg), cause) {
    constructor(key: Str, vararg args: Any) : this(Msg.Key(key, args.toList()))
}

/** What to show for a failure: its translated text when it has one, otherwise its own message. */
fun Throwable.toMsg(fallback: Str = Str.CONNECTION_ERROR): Msg = when (this) {
    is LocalizedIOException -> msg
    else -> message?.takeIf { it.isNotBlank() }?.let { Msg.Raw(it) } ?: Msg.Key(fallback)
}

class Strings(val lang: Lang) {
    operator fun get(key: Str): String = lang.table[key] ?: key.en

    /** Fills {0}, {1}… with [args]; an argument that is itself a [Msg] or [Str] is translated first. */
    fun format(key: Str, vararg args: Any): String = fill(get(key), args.toList())

    fun of(msg: Msg): String = when (msg) {
        is Msg.Raw -> msg.text
        is Msg.Key -> fill(get(msg.key), msg.args)
    }

    fun pid(pid: Pid): String = get(pid.labelKey)
    fun dtcKind(kind: DtcKind): String = get(kind.labelKey)
    fun describe(dtc: Dtc): String = DtcInfo.describe(dtc.code, lang)

    private fun fill(text: String, args: List<Any>): String =
        args.foldIndexed(text) { i, acc, a ->
            acc.replace("{$i}", when (a) {
                is Msg -> of(a)
                is Str -> get(a)
                else -> a.toString()
            })
        }
}

/**
 * Every text in the app, with its English wording. Placeholders are {0}, {1}…; translations must
 * keep the same ones (a unit test checks). Counts are written as "Label: 3" to avoid plural rules.
 */
enum class Str(val en: String) {
    // Tabs and common words
    TAB_DASHBOARD("Dashboard"),
    TAB_DATA("Data"),
    TAB_FAULTS("Faults"),
    TAB_HISTORY("History"),
    CONNECTION("Connection"),
    CONNECTED("Connected"),
    CONNECTING("Connecting"),
    CONNECTING_ELLIPSIS("Connecting…"),
    WAITING("Waiting"),
    NOT_CONNECTED("Not connected"),
    CANCEL("Cancel"),
    DELETE("Delete"),
    NO_DATA("No data"),

    // Splash
    SPLASH_DEMO_STARTING("Starting demo mode…"),
    SPLASH_CONNECTING("Connecting to {0}…"),
    SPLASH_DEMO_READY("Demo mode ready"),
    SPLASH_CONNECTED("Connected to {0}"),
    SPLASH_PREPARING("Getting ready…"),

    // Live values
    RPM("RPM"),
    SPEED("Speed"),
    COOLANT_TEMP("Coolant temp"),
    INTAKE_TEMP("Intake air temp"),
    OUTSIDE_TEMP("Outside temp"),
    OUTSIDE_SHORT("Outside {0}"),
    ENGINE_LOAD("Engine load"),
    ACCELERATOR("Accelerator"),
    BATTERY_VOLTAGE("Battery voltage"),
    BATTERY("Battery"),

    // Data screen
    ALL_DATA("All data"),
    LIVE("Live"),
    LIVE_HZ("Live · {0} Hz"),
    VEHICLE("Vehicle"),
    UNKNOWN_VEHICLE("Unknown vehicle"),
    ADAPTER("Adapter"),
    STANDARD_OBD("Standard OBD"),
    OTHER_DATA("Other data this car supports"),
    OTHER_DATA_HINT("These values are read in turns and refresh every few seconds."),
    BRAND_DATA("Maker data ({0})"),
    BRAND_DATA_HINT("Read straight from the engine and gearbox control units. These are not part of the OBD standard, so only values your car answers sensibly are shown."),
    BRAND_OIL_TEMP("Engine oil temperature"),
    BRAND_GEARBOX_TEMP("Gearbox oil temperature"),
    BOOST("Boost pressure"),
    MB_TITLE("VW measuring blocks"),
    MB_HINT("For older VW group cars (about 2004–2013). Pick a control unit and a group, then read. Live values pause for a moment while reading."),
    MB_UNIT_ENGINE("Engine"),
    MB_UNIT_GEARBOX("Gearbox"),
    MB_UNIT_CLIMATE("Climate"),
    MB_UNIT_INSTRUMENTS("Instruments"),
    MB_GROUP("Group {0}"),
    MB_READ("Read"),
    MB_READING("Reading…"),
    MB_NO_ANSWER("No answer. This control unit or group may not exist in your car."),
    MB_VALUE("Value {0}"),
    NOTIF_CHANNEL("Connection status"),
    NOTIF_CONNECTING("Connecting to {0}…"),
    NOTIF_CONNECTED("Connected to {0}. Live data and the drive log keep running."),
    NOTIF_WAITING("Waiting for the car. It reconnects when the ignition is on."),
    BG_TITLE("Running in the background"),
    BG_HINT("Some phones (e.g. Xiaomi, Samsung) stop apps in the background to save battery. Set Revora's battery setting to \"No restrictions\" so the drive log keeps running with the screen off."),
    BG_OK("Battery: no restrictions. Revora keeps running with the screen off."),
    BG_OPEN("Open battery settings"),
    PRESET_MINIMAL("Minimal"),
    PRESET_SPORT("Sport"),
    PRESET_ECO("Eco"),
    PRESET_DIAGNOSTIC("Diagnostic"),
    GAUGE_NO_DATA("No data"),
    GAUGE_NORMAL("Normal"),
    GAUGE_HIGH("High"),
    GAUGE_LOW("Low"),
    DASH_EDIT("Edit"),
    DASH_ABOUT("What is this?"),
    DASH_DONE("Done"),
    DASH_LAYOUT("Layout"),
    DASH_RESET("Reset to layout"),
    DASH_ADD_TILE("Add tile"),
    DASH_ADD_PAGE("Add page"),
    DASH_REMOVE_PAGE("Remove page"),
    DASH_REMOVE_TILE("Remove tile"),
    DASH_MOVE_EARLIER("Move earlier"),
    DASH_MOVE_LATER("Move later"),
    DASH_STYLE("Style"),
    DASH_SIZE("Size"),
    DASH_WARNINGS("Warnings"),
    DASH_PAGE("Page {0} of {1}"),
    DASH_EMPTY("This page is empty. Tap Edit to add tiles."),
    DASH_OFFLINE("Values appear once the adapter is connected."),
    DASH_PICK_VALUE("Pick a value"),
    DASH_DRAG_HINT("Hold a tile and drag it to move it."),
    STYLE_DIGITAL("Number"),
    STYLE_ARC("Dial"),
    STYLE_BAR("Bar"),
    STYLE_SPARKLINE("Graph"),
    THEME("Theme"),
    THEME_DARK("Dark"),
    THEME_LIGHT("Light"),
    THEME_CONTRAST("High contrast"),
    BOOT_START("Open when the car starts"),
    BOOT_HINT("For screens built into the car: Revora opens and connects by itself when the ignition turns on."),
    BOOT_NEEDS_OVERLAY("Android only lets an app open by itself when \"Display over other apps\" is allowed for it."),
    BOOT_ALLOW("Allow display over other apps"),
    CU_TITLE("Control units"),
    CU_HINT("Part number, software version and coding of each control unit. Read only: nothing in the car is changed. Live values pause for about half a minute."),
    CU_READ("Read control units"),
    CU_READING("Reading {0}…"),
    CU_NONE("No control unit answered. Switch the ignition on and try again."),
    CU_PART("Part number"),
    CU_SOFTWARE("Software"),
    CU_CODING("Coding"),
    CU_BRAKES("Brakes"),
    CU_CENTRAL_ELECTRICS("Central electrics"),
    CU_AIRBAG("Airbag"),
    CU_GATEWAY("Gateway"),
    CU_STEERING("Steering"),
    DTC_SEV_STOP("Stop driving"),
    DTC_SEV_SOON("Check soon"),
    DTC_SEV_LATER("Can wait"),
    DTC_ADVICE_STOP("Stop when it is safe and switch the engine off. Driving on can damage the engine."),
    DTC_ADVICE_SOON("Drive gently and have it checked in the next few days."),
    DTC_ADVICE_LATER("Safe to drive. Have it fixed at the next service; it may fail an emissions inspection."),
    DTC_ADVICE_MISFIRE("If the engine warning light flashes, slow down and stop: misfires can damage the catalytic converter."),
    DTC_SEV_SUMMARY("Most urgent: {0}"),
    DTC_SEV_DISCLAIMER("A guide from the code alone, not a mechanic's diagnosis."),
    ADAPTER_CHECK("Adapter check"),
    ADAPTER_STN("STN chip: the most reliable kind of adapter."),
    ADAPTER_OK("Genuine-looking ELM327. Everything in the app should work."),
    ADAPTER_CLONE("Probably a clone chip. Live data and fault codes usually work; for coding a better adapter is safer."),
    ADAPTER_LIMITED("This adapter can't talk to single control units. Live data and fault codes work; control units and coding won't."),
    ADAPTER_REASON_V15("It reports ELM327 v1.5, a version the original maker never released."),
    ADAPTER_REASON_ANY_OK("It accepts commands that don't exist, so its answers can't be fully trusted."),
    ADAPTER_REASON_MISSING("Commands it doesn't know: {0}"),
    ADAPTER_RECOMMENDED("Recommended adapters: {0}"),
    READINESS("Emission self-tests"),
    READINESS_SUMMARY("{0} of {1} tests complete"),
    READINESS_ALL_DONE("All tests complete: ready for an emissions inspection."),
    READINESS_HINT("\"Not yet\" is normal after clearing codes or a battery change. Drive normally for a few days, city and highway, and they complete on their own."),
    MON_COMPLETE("Complete"),
    MON_INCOMPLETE("Not yet"),
    MON_MISFIRE("Misfire"),
    MON_FUEL_SYSTEM("Fuel system"),
    MON_COMPONENTS("Sensors and parts"),
    MON_CATALYST("Catalytic converter"),
    MON_HEATED_CATALYST("Heated catalyst"),
    MON_EVAP("Fuel vapour (EVAP)"),
    MON_SECONDARY_AIR("Secondary air"),
    MON_AC("A/C refrigerant"),
    MON_O2_SENSOR("Oxygen sensor"),
    MON_O2_HEATER("Oxygen sensor heater"),
    MON_EGR("EGR / variable valve timing"),
    MON_NMHC_CATALYST("NMHC catalyst"),
    MON_NOX("NOx / AdBlue"),
    MON_BOOST("Boost pressure"),
    MON_EXHAUST_SENSOR("Exhaust gas sensor"),
    MON_PARTICULATE_FILTER("Particulate filter (DPF)"),
    DRIVE_ANALYSIS("Drive analysis"),
    DRIVE_SCORE("Drive score"),
    DA_HARSH_BRAKE("Hard braking: {0}×. Looking further ahead saves brakes and fuel."),
    DA_HARSH_ACCEL("Hard acceleration: {0}×."),
    DA_COLD_REVS("Above 3000 rpm for {0} s while the engine was still cold. Let it warm up first."),
    DA_LONG_IDLE("The engine idled for {0} min, {1}% of the drive."),
    DA_OVERHEAT("Coolant reached {0}. Have the cooling system checked."),
    DA_NEVER_WARM("After {0} min the engine was still only {1}. The thermostat may be stuck open."),
    DA_LOW_CHARGING("Battery voltage fell to {0} with the engine running. Have the battery and alternator checked."),
    DA_SMOOTH("Smooth driving: no hard braking or acceleration."),

    // Connection screen
    CONNECTED_WITH("Connected · {0}"),
    PERMISSION_NEEDED("Permission needed"),
    RETRYING("Retrying"),
    PICK_ADAPTER("Pick your adapter below"),
    ALLOW("Allow"),
    ALLOW_HINT("If no window opens, the settings page opens: Permissions > Nearby devices > Allow."),
    DISCONNECT("Disconnect"),
    ADAPTER_HINT_CLASSIC("Classic Bluetooth: Vgate iCar Pro BT 3.0, OBDLink LX/MX+, most cheap ELM327. Pair it in your phone's Bluetooth settings first."),
    ADAPTER_HINT_BLE("Bluetooth LE: Vgate iCar Pro BLE, vLinker, OBDLink CX, Veepeak BLE. No pairing needed, the app searches for it."),
    ADAPTER_HINT_WIFI("Wi-Fi: ELM327 Wi-Fi, Vgate iCar Wi-Fi, vLinker Wi-Fi. The phone joins the adapter's Wi-Fi network."),
    CLASSIC_PAIRED("Classic Bluetooth (paired)"),
    REFRESH("Refresh"),
    BT_OFF_OR_DENIED("Bluetooth is off or permission was denied"),
    NO_PAIRED("No paired devices. Pair the adapter in your phone's Bluetooth settings (PIN is usually 1234 or 0000)."),
    CONNECT("Connect"),
    NOT_OBD("Not OBD?"),
    BLE_ADAPTER("Bluetooth LE adapter"),
    SEARCHING("Searching…"),
    SEARCH("Search"),
    BLE_INTRO("BLE adapters (Vgate BLE, vLinker, OBDLink CX, Veepeak…) are not paired in the phone settings. Plug in the adapter, turn the ignition on, then tap \"{0}\"."),
    WIFI_ADAPTER("Wi-Fi adapter"),
    WIFI_INTRO("First join the adapter's network in your phone's Wi-Fi settings (usually called WiFi_OBDII, OBDII or V-LINK). Most adapters use the address 192.168.0.10:35000."),
    WIFI_ADDRESS("Address (IP:port)"),
    WIFI_CONNECT("Connect via Wi-Fi"),
    SETTINGS("Settings"),
    APPEARANCE("Appearance"),
    STARTUP("Starting automatically"),
    HELP("Help & troubleshooting"),
    AUTO_CONNECT("Connect automatically on start"),
    DEMO_MODE("Demo mode (no car)"),
    LANGUAGE("Language"),
    LANGUAGE_SYSTEM("Phone language"),
    UNITS("Units"),
    SPEED_DISTANCE("Speed and distance"),
    TEMPERATURE("Temperature"),
    PRESSURE("Pressure"),
    ADAPTER_LOG("Adapter log"),
    ADAPTER_LOG_HINT("If an adapter or car doesn't work, share this log. It holds the commands sent to the adapter and its replies, no personal data."),
    SHARE_LOG("Share log"),
    SHARE_LOG_SUBJECT("Revora adapter log"),

    // Faults screen
    FAULT_CODES("Fault codes"),
    LAST_READ("Last read {0}"),
    FAULT_SUBTITLE("Engine and transmission (OBD-II)"),
    READ_CODES("Read codes"),
    CLEAR_CODES("Clear codes"),
    FAULT_HINT_CONNECTED("Turn the ignition on (the engine may run) and tap \"{0}\"."),
    FAULT_HINT_DISCONNECTED("Connect to the adapter first. Not near the car? Turn on demo mode in the Connection tab to try it."),
    CODES_CLEARED("Codes cleared. If the fault is still there, it comes back on the next drive."),
    FAULT_FOOTER("This screen reads the engine control unit and any other unit that answers standard OBD (often the transmission). ABS, airbag, A/C and other units need manufacturer protocols; that part comes later."),
    CLEAR_TITLE("Clear the codes?"),
    CLEAR_BODY("• Engine off, ignition on.\n• Stored and pending codes and freeze frame data are erased, the engine light goes out.\n• Emission readiness tests reset; they complete by themselves over a few drives.\n• It does not fix the fault: if the problem remains, the code comes back.\n\nTake a screenshot of the codes before clearing."),
    CLEAR("Clear"),
    MIL("Check engine light"),
    NOT_READ_YET("Not read yet"),
    MIL_UNKNOWN("The car did not report the lamp state"),
    MIL_ON("Check engine light is ON"),
    MIL_OFF("Check engine light is off"),
    STORED_CODES("Stored codes: {0}"),
    NO_STORED_CODES("No stored codes"),
    NO_CODES("No fault codes"),
    CODES_FOUND("Codes found: {0}"),
    MANUFACTURER_HINT("For details you may need a manufacturer tool (for example VCDS, OBDeleven or FORScan)."),
    FREEZE_FRAME("Values when the fault was set"),
    DTC_STORED("Stored"),
    DTC_PENDING("Pending"),
    DTC_PERMANENT("Permanent"),
    FAULT_CONNECT_FIRST("Connect to the adapter first (or turn on demo mode in the Connection tab)."),
    READING_CODES("Reading fault codes…"),
    READ_FAILED("Couldn't read: {0}"),
    CLEARING_CODES("Clearing codes…"),
    CLEAR_NOT_CONFIRMED("The car did not confirm the clear command. The ignition must be on and the engine off."),
    CLEAR_FAILED("Couldn't clear: {0}"),

    // History
    YOUR_DRIVES("Your drives"),
    TOTAL("Total"),
    DRIVES("Drives"),
    DURATION("Time"),
    NO_DRIVES("No drives yet. Drives are saved automatically when you connect to the car and start the engine."),
    HOURS_MINUTES("{0} h {1} min"),
    MINUTES("{0} min"),
    MAX_VALUE("max {0}"),
    DISTANCE("Distance"),
    AVG_SPEED("Avg speed"),
    MAX_SPEED("Max speed"),
    MAX_RPM("Max RPM"),
    IDLE("Idle"),
    MAX_COOLANT("Max coolant"),
    MIN_BATTERY("Min battery"),
    DELETE_DRIVE_TITLE("Delete this drive?"),
    DELETE_DRIVE_BODY("This record is deleted for good."),

    // Errors
    CONNECTION_ERROR("Connection error"),
    CONNECTION_CLOSED("Connection closed"),
    ADAPTER_LINK_LOST("Lost the link to the adapter"),
    SCAN_PERMISSION_NEEDED("Permission is needed to search."),
    BT_PERMISSION_DENIED("Bluetooth permission was not granted. Tap \"{0}\" below."),
    NO_BT_PERMISSION("No Bluetooth permission"),
    NO_BLE_FOUND("No BLE device found. Is the adapter plugged in and the ignition on?"),
    BLE_SCAN_FAILED("BLE search failed"),
    BT_OFF("Bluetooth is off"),
    NO_BLUETOOTH("This phone has no Bluetooth"),
    BLE_SCAN_NOT_STARTED("BLE search didn't start (code {0}). Try turning Bluetooth off and on."),
    BLE_CONNECT_FAILED("Couldn't connect to the BLE adapter (status {0}). Is the ignition on?"),
    BLE_START_FAILED("Couldn't start the BLE connection"),
    BLE_SERVICES_FAILED("Couldn't read the BLE services"),
    BLE_NOT_OBD("This BLE device doesn't look like an OBD adapter (no OBD service)."),
    BLE_NO_REPLY("The BLE adapter didn't answer. Is the ignition on and the adapter nearby?"),
    BLE_WRITE_FAILED("Couldn't write to the BLE adapter"),
    BT_BLOCKED("Android blocked the connection because a permission is missing.\n{0}"),
    BT_CONNECT_FAILED("Couldn't connect to the adapter (is the ignition on?)\n{0}"),
    WIFI_CONNECT_FAILED("Couldn't connect to the Wi-Fi adapter ({0}). Is the phone on the adapter's Wi-Fi network?"),
    VEHICLE_NO_REPLY("The car is not answering. Is the ignition on?{0}"),
    ADAPTER_NO_REPLY("The adapter is not answering. Try unplugging it and plugging it back in."),
    VEHICLE_LINK_LOST("Lost the link to the car. Was the ignition turned off?"),
    ADAPTER_TIMEOUT("The adapter didn't answer \"{0}\" in time"),
    ADAPTER_CLOSED("The adapter closed the connection"),

    // Fault code groups (when a code has no exact text)
    DTC_MANUFACTURER("Manufacturer-specific code ({0})"),
    DTC_GROUP_FUEL_AIR("Fuel and air metering"),
    DTC_GROUP_IGNITION("Ignition / misfire"),
    DTC_GROUP_EMISSIONS("Emission controls"),
    DTC_GROUP_SPEED_IDLE("Speed, idle and electrics"),
    DTC_GROUP_ECU("Engine computer and outputs"),
    DTC_GROUP_TRANSMISSION("Transmission"),
    DTC_GROUP_HYBRID("Hybrid system"),
    DTC_GROUP_POWERTRAIN("Engine / transmission"),
    DTC_GROUP_CHASSIS("Chassis (ABS, ESP, steering)"),
    DTC_GROUP_BODY("Body (airbag, A/C, comfort)"),
    DTC_GROUP_NETWORK("Communication between control units (CAN)"),
    DTC_GROUP_UNKNOWN("Unknown code"),

    // OBD values (mode 01 PIDs), one per Pid: PID_<name>
    PID_ENGINE_LOAD("Engine load"),
    PID_COOLANT_TEMP("Coolant temperature"),
    PID_RPM("Engine speed"),
    PID_SPEED("Vehicle speed"),
    PID_INTAKE_TEMP("Intake air temperature"),
    PID_THROTTLE("Throttle position"),
    PID_AMBIENT_TEMP("Outside temperature"),
    PID_SHORT_FUEL_TRIM_1("Short term fuel trim (B1)"),
    PID_LONG_FUEL_TRIM_1("Long term fuel trim (B1)"),
    PID_SHORT_FUEL_TRIM_2("Short term fuel trim (B2)"),
    PID_LONG_FUEL_TRIM_2("Long term fuel trim (B2)"),
    PID_FUEL_PRESSURE("Fuel pressure"),
    PID_MAP("Intake manifold pressure"),
    PID_TIMING_ADVANCE("Ignition timing advance"),
    PID_MAF("Air flow (MAF)"),
    PID_RUN_TIME("Engine run time"),
    PID_DISTANCE_WITH_MIL("Distance with engine light on"),
    PID_FUEL_RAIL_PRESSURE("Fuel rail pressure"),
    PID_COMMANDED_EGR("Commanded EGR"),
    PID_FUEL_LEVEL("Fuel level"),
    PID_DISTANCE_SINCE_CLEAR("Distance since codes cleared"),
    PID_BARO("Barometric pressure"),
    PID_CATALYST_TEMP_1("Catalyst temperature (B1S1)"),
    PID_MODULE_VOLTAGE("Control module voltage"),
    PID_ABSOLUTE_LOAD("Absolute load"),
    PID_LAMBDA("Commanded lambda"),
    PID_RELATIVE_THROTTLE("Relative throttle position"),
    PID_ACCEL_PEDAL_D("Accelerator pedal (D)"),
    PID_ACCEL_PEDAL_E("Accelerator pedal (E)"),
    PID_THROTTLE_ACTUATOR("Commanded throttle"),
    PID_ETHANOL("Ethanol content"),
    PID_OIL_TEMP("Oil temperature"),
    PID_FUEL_RATE("Fuel consumption"),
    PID_DEMANDED_TORQUE("Demanded torque"),
    PID_ACTUAL_TORQUE("Actual torque"),

    // Plain-language layer (Explain): topics, status words and one-line explanations, INFO_<Pid name>
    TOPIC_ENGINE("Engine"),
    TOPIC_DRIVING("Driving"),
    TOPIC_TEMPS("Temperatures"),
    TOPIC_FUEL("Fuel"),
    TOPIC_ELECTRIC("Electrical"),
    TOPIC_EMISSIONS("Exhaust & emissions"),
    STATUS_NORMAL("Normal"),
    STATUS_LOW("Low"),
    STATUS_HIGH("High"),
    STATUS_WARMING("Warming up"),
    NORMAL_RANGE("Normal: {0}"),
    EXPERT_MODE("Expert mode"),
    EXPERT_MODE_HINT("Also shows technical values such as fuel trims and sensor signals."),
    INFO_RPM("How fast the engine is turning. About 700 at idle; keep it lower until the engine is warm."),
    INFO_SPEED("How fast the car is going, as the engine computer measures it."),
    INFO_COOLANT_TEMP("How warm the engine is. Drive gently until it is warm; if it gets too hot, stop and let it cool."),
    INFO_INTAKE_TEMP("Temperature of the air the engine breathes in. Cooler air gives a little more power."),
    INFO_AMBIENT_TEMP("Temperature outside the car."),
    INFO_ENGINE_LOAD("How hard the engine is working right now, from 0 to 100%."),
    INFO_THROTTLE("How far the engine's air valve (throttle) is open. It follows the gas pedal."),
    INFO_BATTERY("Voltage of the car battery. About 12.6 V with the engine off, 13.8 to 14.7 V while it runs."),
    INFO_SHORT_FUEL_TRIM_1("Quick correction the engine makes to the amount of fuel (bank 1). Close to 0 is ideal."),
    INFO_LONG_FUEL_TRIM_1("Learned long-term fuel correction (bank 1). Values far from 0 can mean an air leak or a weak sensor."),
    INFO_SHORT_FUEL_TRIM_2("Quick fuel correction for bank 2 (only V-shaped engines have one). Close to 0 is ideal."),
    INFO_LONG_FUEL_TRIM_2("Learned long-term fuel correction for bank 2 (V-shaped engines). Values far from 0 need a look."),
    INFO_FUEL_PRESSURE("Pressure of the fuel delivered to the engine."),
    INFO_MAP("Air pressure inside the intake. On turbo engines it rises above outside pressure when the turbo pushes air in."),
    INFO_TIMING_ADVANCE("How early the spark plugs fire. The engine adjusts it all the time for power and to avoid knocking."),
    INFO_MAF("Amount of air flowing into the engine. More air means more fuel and more power."),
    INFO_RUN_TIME("Time since the engine was started."),
    INFO_DISTANCE_WITH_MIL("Distance driven while the engine warning light was on. Above 0 means a fault is waiting to be checked."),
    INFO_FUEL_RAIL_PRESSURE("Pressure in the fuel rail that feeds the injectors. Direct-injection engines run very high pressure."),
    INFO_COMMANDED_EGR("How much exhaust gas the engine sends back into the intake to lower emissions."),
    INFO_FUEL_LEVEL("How full the fuel tank is."),
    INFO_DISTANCE_SINCE_CLEAR("Distance driven since fault codes were last cleared. Inspections may check this."),
    INFO_BARO("Outside air pressure. It drops when you drive up into the mountains."),
    INFO_CATALYST_TEMP_1("Temperature of the catalytic converter, which cleans the exhaust. It needs to be hot to work."),
    INFO_MODULE_VOLTAGE("Voltage measured by the engine computer. It should be close to the battery voltage."),
    INFO_ABSOLUTE_LOAD("Engine load worked out from the air it takes in. On turbo engines it can go above 100%."),
    INFO_LAMBDA("The air-to-fuel mix the engine is aiming for. 1.0 is the ideal mix; below 1 is richer, above 1 leaner."),
    INFO_RELATIVE_THROTTLE("Throttle opening compared with its learned closed position."),
    INFO_ACCEL_PEDAL_D("Gas pedal position, as seen by its first sensor."),
    INFO_ACCEL_PEDAL_E("Gas pedal position from its second sensor, which double-checks the first one."),
    INFO_THROTTLE_ACTUATOR("How far the engine computer is telling the throttle to open."),
    INFO_ETHANOL("Share of ethanol in the fuel. Only flex-fuel cars report it."),
    INFO_OIL_TEMP("Engine oil temperature. Oil warms up slower than coolant; avoid high revs until it is warm."),
    INFO_FUEL_RATE("Fuel the engine is using right now, in litres per hour."),
    INFO_DEMANDED_TORQUE("Pulling power the driver is asking for, as a share of the engine's maximum."),
    INFO_ACTUAL_TORQUE("Pulling power the engine is actually delivering, as a share of its maximum."),
    INFO_BRAND_OIL_TEMP("Engine oil temperature, read from the engine computer. Avoid high revs until it is warm."),
    INFO_BRAND_GEARBOX_TEMP("Temperature of the automatic gearbox oil. It rises in slow traffic and on long climbs."),
    INFO_BOOST("Extra pressure from the turbo: intake pressure minus outside air pressure. Below zero is vacuum (foot off the gas)."),
    ;

    /** The {0}, {1}… placeholders this text uses. */
    val placeholders: Set<String> get() = Regex("\\{\\d}").findAll(en).map { it.value }.toSet()
}
