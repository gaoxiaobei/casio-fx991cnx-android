package com.casio.fx991cnx.engine

/**
 * All 47 Scientific Constants (SHIFT + 7 常数) and 40 Unit Conversions (SHIFT + 8 转换)
 * authentically categorized as on the Casio fx-991CN X.
 */
data class ScientificConstant(
    val id: Int,
    val symbol: String,
    val zhName: String,
    val enName: String,
    val value: Double,
    val unit: String,
    val category: ConstantCategory
)

enum class ConstantCategory(val zhName: String, val enName: String) {
    UNIVERSAL("1:通用常数", "1:Universal"),
    ELECTROMAGNETIC("2:电磁常数", "2:Electromagnetic"),
    ATOMIC_NUCLEAR("3:原子与核常数", "3:Atomic & Nuclear"),
    PHYSICO_CHEMICAL("4:物理化学常数", "4:Physico-Chem"),
    ADOPTED("5:采用值", "5:Adopted Values")
}

data class UnitConversion(
    val id: Int,
    val label: String,
    val category: ConversionCategory,
    val convert: (Double) -> Double
)

enum class ConversionCategory(val zhName: String, val enName: String) {
    LENGTH("1:长度", "1:Length"),
    AREA("2:面积", "2:Area"),
    VOLUME("3:体积", "3:Volume"),
    MASS("4:质量", "4:Mass"),
    VELOCITY("5:速度", "5:Velocity"),
    PRESSURE("6:压力", "6:Pressure"),
    ENERGY("7:能量", "7:Energy"),
    POWER("8:功率", "8:Power"),
    TEMPERATURE("9:温度", "9:Temperature")
}

object ConstantsAndConversions {

    val constants: List<ScientificConstant> = listOf(
        // 1: Universal (通用常数)
        ScientificConstant(1, "h", "普朗克常数", "Planck constant", 6.62607015e-34, "J·s", ConstantCategory.UNIVERSAL),
        ScientificConstant(2, "ħ", "约化普朗克常数", "Reduced Planck", 1.054571817e-34, "J·s", ConstantCategory.UNIVERSAL),
        ScientificConstant(3, "c₀", "真空光速", "Speed of light", 299792458.0, "m/s", ConstantCategory.UNIVERSAL),
        ScientificConstant(4, "ε₀", "真空介电常数", "Electric constant", 8.8541878128e-12, "F/m", ConstantCategory.UNIVERSAL),
        ScientificConstant(5, "μ₀", "真空磁导率", "Magnetic constant", 1.25663706212e-6, "N/A²", ConstantCategory.UNIVERSAL),
        ScientificConstant(6, "Z₀", "真空特性阻抗", "Vacuum impedance", 376.730313668, "Ω", ConstantCategory.UNIVERSAL),
        ScientificConstant(7, "G", "万有引力常数", "Gravitation const", 6.67430e-11, "m³/(kg·s²)", ConstantCategory.UNIVERSAL),
        ScientificConstant(8, "lₚ", "普朗克长度", "Planck length", 1.616255e-35, "m", ConstantCategory.UNIVERSAL),
        ScientificConstant(9, "tₚ", "普朗克时间", "Planck time", 5.391247e-44, "s", ConstantCategory.UNIVERSAL),

        // 2: Electromagnetic (电磁常数)
        ScientificConstant(10, "μ_N", "核磁子", "Nuclear magneton", 5.0507837461e-27, "J/T", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(11, "μ_B", "玻尔磁子", "Bohr magneton", 9.2740100783e-24, "J/T", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(12, "e", "元电荷", "Elementary charge", 1.602176634e-19, "C", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(13, "Φ₀", "磁通量子", "Mag flux quantum", 2.067833848e-15, "Wb", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(14, "G₀", "电导量子", "Conductance quant", 7.748091729e-5, "S", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(15, "K_J", "约瑟夫森常数", "Josephson const", 4.835978484e14, "Hz/V", ConstantCategory.ELECTROMAGNETIC),
        ScientificConstant(16, "R_K", "冯·克利青常数", "von Klitzing", 25812.80745, "Ω", ConstantCategory.ELECTROMAGNETIC),

        // 3: Atomic & Nuclear (原子与核常数)
        ScientificConstant(17, "mₚ", "质子质量", "Proton mass", 1.67262192369e-27, "kg", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(18, "mₙ", "中子质量", "Neutron mass", 1.67492749804e-27, "kg", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(19, "mₑ", "电子质量", "Electron mass", 9.1093837015e-31, "kg", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(20, "m_μ", "μ子质量", "Muon mass", 1.883531627e-28, "kg", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(21, "a₀", "玻尔半径", "Bohr radius", 5.29177210903e-11, "m", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(22, "α", "精细结构常数", "Fine-structure", 7.2973525693e-3, "", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(23, "rₑ", "经典电子半径", "Electron radius", 2.8179403262e-15, "m", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(24, "λ_C", "电子康普顿波长", "Compton wavelen", 2.42631023867e-12, "m", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(25, "γₚ", "质子旋磁比", "Proton gyromag", 2.6752218744e8, "s⁻¹·T⁻¹", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(26, "λ_Cp", "质子康普顿波长", "Proton Compton", 1.32140985539e-15, "m", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(27, "λ_Cn", "中子康普顿波长", "Neutron Compton", 1.31959090581e-15, "m", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(28, "R∞", "里德伯常数", "Rydberg constant", 10973731.568160, "m⁻¹", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(29, "μₚ", "质子磁矩", "Proton mag mom", 1.41060679736e-26, "J/T", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(30, "μₑ", "电子磁矩", "Electron mag mom", -9.2847647043e-24, "J/T", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(31, "μₙ", "中子磁矩", "Neutron mag mom", -9.6623651e-27, "J/T", ConstantCategory.ATOMIC_NUCLEAR),
        ScientificConstant(32, "μ_μ", "μ子磁矩", "Muon mag mom", -4.49044830e-26, "J/T", ConstantCategory.ATOMIC_NUCLEAR),

        // 4: Physico-Chemical (物理化学常数)
        ScientificConstant(33, "u", "原子质量常数", "Atomic mass unit", 1.66053906660e-27, "kg", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(34, "F", "法拉第常数", "Faraday constant", 96485.33212, "C/mol", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(35, "Nₐ", "阿伏伽德罗常数", "Avogadro const", 6.02214076e23, "mol⁻¹", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(36, "k", "玻尔兹曼常数", "Boltzmann const", 1.380649e-23, "J/K", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(37, "Vₘ", "理想气体摩尔体积", "Molar volume", 0.02271095464, "m³/mol", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(38, "R", "摩尔气体常数", "Molar gas const", 8.314462618, "J/(mol·K)", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(39, "c₁", "第一辐射常数", "1st radiation", 3.741771852e-16, "W·m²", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(40, "c₂", "第二辐射常数", "2nd radiation", 1.438776877e-2, "m·K", ConstantCategory.PHYSICO_CHEMICAL),
        ScientificConstant(41, "σ", "斯特藩-玻尔兹曼常数", "Stefan-Boltzmann", 5.670374419e-8, "W/(m²·K⁴)", ConstantCategory.PHYSICO_CHEMICAL),

        // 5: Adopted Values (采用值)
        ScientificConstant(42, "g", "标准重力加速度", "Standard gravity", 9.80665, "m/s²", ConstantCategory.ADOPTED),
        ScientificConstant(43, "atm", "标准大气压", "Standard atm", 101325.0, "Pa", ConstantCategory.ADOPTED),
        ScientificConstant(44, "R_K90", "常规冯克利青", "Conv von Klitzing", 25812.807, "Ω", ConstantCategory.ADOPTED),
        ScientificConstant(45, "K_J90", "常规约瑟夫森", "Conv Josephson", 4.835979e14, "Hz/V", ConstantCategory.ADOPTED),
        ScientificConstant(46, "t", "摄氏温度零点", "Celsius zero", 273.15, "K", ConstantCategory.ADOPTED),
        ScientificConstant(47, "cal", "热化学卡", "Thermochem cal", 4.184, "J", ConstantCategory.ADOPTED)
    )

    val conversions: List<UnitConversion> = listOf(
        // Length (12)
        UnitConversion(1, "in▶cm", ConversionCategory.LENGTH) { it * 2.54 },
        UnitConversion(2, "cm▶in", ConversionCategory.LENGTH) { it / 2.54 },
        UnitConversion(3, "ft▶m", ConversionCategory.LENGTH) { it * 0.3048 },
        UnitConversion(4, "m▶ft", ConversionCategory.LENGTH) { it / 0.3048 },
        UnitConversion(5, "yd▶m", ConversionCategory.LENGTH) { it * 0.9144 },
        UnitConversion(6, "m▶yd", ConversionCategory.LENGTH) { it / 0.9144 },
        UnitConversion(7, "mile▶km", ConversionCategory.LENGTH) { it * 1.609344 },
        UnitConversion(8, "km▶mile", ConversionCategory.LENGTH) { it / 1.609344 },
        UnitConversion(9, "n mile▶m", ConversionCategory.LENGTH) { it * 1852.0 },
        UnitConversion(10, "m▶n mile", ConversionCategory.LENGTH) { it / 1852.0 },
        UnitConversion(11, "pc▶km", ConversionCategory.LENGTH) { it * 3.085677581e13 },
        UnitConversion(12, "km▶pc", ConversionCategory.LENGTH) { it / 3.085677581e13 },

        // Area (2)
        UnitConversion(13, "acre▶m²", ConversionCategory.AREA) { it * 4046.8564224 },
        UnitConversion(14, "m²▶acre", ConversionCategory.AREA) { it / 4046.8564224 },

        // Volume (4)
        UnitConversion(15, "gal(US)▶L", ConversionCategory.VOLUME) { it * 3.785411784 },
        UnitConversion(16, "L▶gal(US)", ConversionCategory.VOLUME) { it / 3.785411784 },
        UnitConversion(17, "gal(UK)▶L", ConversionCategory.VOLUME) { it * 4.54609 },
        UnitConversion(18, "L▶gal(UK)", ConversionCategory.VOLUME) { it / 4.54609 },

        // Mass (4)
        UnitConversion(19, "oz▶g", ConversionCategory.MASS) { it * 28.349523125 },
        UnitConversion(20, "g▶oz", ConversionCategory.MASS) { it / 28.349523125 },
        UnitConversion(21, "lb▶kg", ConversionCategory.MASS) { it * 0.45359237 },
        UnitConversion(22, "kg▶lb", ConversionCategory.MASS) { it / 0.45359237 },

        // Velocity (2)
        UnitConversion(23, "km/h▶m/s", ConversionCategory.VELOCITY) { it / 3.6 },
        UnitConversion(24, "m/s▶km/h", ConversionCategory.VELOCITY) { it * 3.6 },

        // Pressure (8)
        UnitConversion(25, "atm▶Pa", ConversionCategory.PRESSURE) { it * 101325.0 },
        UnitConversion(26, "Pa▶atm", ConversionCategory.PRESSURE) { it / 101325.0 },
        UnitConversion(27, "mmHg▶Pa", ConversionCategory.PRESSURE) { it * 133.322387415 },
        UnitConversion(28, "Pa▶mmHg", ConversionCategory.PRESSURE) { it / 133.322387415 },
        UnitConversion(29, "kgf/cm²▶Pa", ConversionCategory.PRESSURE) { it * 98066.5 },
        UnitConversion(30, "Pa▶kgf/cm²", ConversionCategory.PRESSURE) { it / 98066.5 },
        UnitConversion(31, "lbf/in²▶kPa", ConversionCategory.PRESSURE) { it * 6.894757293 },
        UnitConversion(32, "kPa▶lbf/in²", ConversionCategory.PRESSURE) { it / 6.894757293 },

        // Energy (4)
        UnitConversion(33, "kgf·m▶J", ConversionCategory.ENERGY) { it * 9.80665 },
        UnitConversion(34, "J▶kgf·m", ConversionCategory.ENERGY) { it / 9.80665 },
        UnitConversion(35, "J▶cal", ConversionCategory.ENERGY) { it / 4.1868 },
        UnitConversion(36, "cal▶J", ConversionCategory.ENERGY) { it * 4.1868 },

        // Power (2)
        UnitConversion(37, "hp▶kW", ConversionCategory.POWER) { it * 0.74569987158 },
        UnitConversion(38, "kW▶hp", ConversionCategory.POWER) { it / 0.74569987158 },

        // Temperature (2)
        UnitConversion(39, "°F▶°C", ConversionCategory.TEMPERATURE) { (it - 32.0) * 5.0 / 9.0 },
        UnitConversion(40, "°C▶°F", ConversionCategory.TEMPERATURE) { it * 9.0 / 5.0 + 32.0 }
    )

    fun constantsByCategory(cat: ConstantCategory): List<ScientificConstant> =
        constants.filter { it.category == cat }

    fun conversionsByCategory(cat: ConversionCategory): List<UnitConversion> =
        conversions.filter { it.category == cat }
}
