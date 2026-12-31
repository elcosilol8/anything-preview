package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Machine profile catalog for scheduling capacity.
 */
/** Machine profiles for scheduling capacity (chunk A, 28 entries). */
public object MachineProfileChunkA {
    /** Entries in chunk A. */
    public val entries: List<MachineProfileDescriptor> = listOf(
        MachineProfileDescriptor(
            name = "github-ubuntu-2core",
            cpuCores = 2.0,
            memoryMb = 7168,
            diskMb = 14000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-ubuntu-4core",
            cpuCores = 4.0,
            memoryMb = 16384,
            diskMb = 150000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-ubuntu-8core",
            cpuCores = 8.0,
            memoryMb = 32768,
            diskMb = 150000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-ubuntu-16core",
            cpuCores = 16.0,
            memoryMb = 65536,
            diskMb = 150000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-windows-4core",
            cpuCores = 4.0,
            memoryMb = 16384,
            diskMb = 150000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-macos-3core",
            cpuCores = 3.0,
            memoryMb = 14336,
            diskMb = 14000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "github-macos-12core",
            cpuCores = 12.0,
            memoryMb = 65536,
            diskMb = 150000,
            hasGpu = false,
            category = "ci",
        ),
        MachineProfileDescriptor(
            name = "local-laptop-8core",
            cpuCores = 8.0,
            memoryMb = 16384,
            diskMb = 512000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "local-laptop-16core",
            cpuCores = 16.0,
            memoryMb = 32768,
            diskMb = 1024000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "local-desktop-32core",
            cpuCores = 32.0,
            memoryMb = 65536,
            diskMb = 2048000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "render-node-gpu",
            cpuCores = 16.0,
            memoryMb = 65536,
            diskMb = 1024000,
            hasGpu = true,
            category = "render",
        ),
        MachineProfileDescriptor(
            name = "render-node-cpu",
            cpuCores = 32.0,
            memoryMb = 131072,
            diskMb = 2048000,
            hasGpu = false,
            category = "render",
        ),
        MachineProfileDescriptor(
            name = "build-server-64core",
            cpuCores = 64.0,
            memoryMb = 262144,
            diskMb = 4096000,
            hasGpu = false,
            category = "build",
        ),
        MachineProfileDescriptor(
            name = "build-server-32core",
            cpuCores = 32.0,
            memoryMb = 131072,
            diskMb = 2048000,
            hasGpu = false,
            category = "build",
        ),
        MachineProfileDescriptor(
            name = "small-vm-1core",
            cpuCores = 1.0,
            memoryMb = 2048,
            diskMb = 20000,
            hasGpu = false,
            category = "vm",
        ),
        MachineProfileDescriptor(
            name = "small-vm-2core",
            cpuCores = 2.0,
            memoryMb = 4096,
            diskMb = 40000,
            hasGpu = false,
            category = "vm",
        ),
        MachineProfileDescriptor(
            name = "medium-vm-4core",
            cpuCores = 4.0,
            memoryMb = 16384,
            diskMb = 80000,
            hasGpu = false,
            category = "vm",
        ),
        MachineProfileDescriptor(
            name = "large-vm-8core",
            cpuCores = 8.0,
            memoryMb = 32768,
            diskMb = 160000,
            hasGpu = false,
            category = "vm",
        ),
        MachineProfileDescriptor(
            name = "galaxy-a05-device",
            cpuCores = 8.0,
            memoryMb = 4096,
            diskMb = 64000,
            hasGpu = true,
            category = "device",
        ),
        MachineProfileDescriptor(
            name = "pixel-8-device",
            cpuCores = 9.0,
            memoryMb = 8192,
            diskMb = 128000,
            hasGpu = true,
            category = "device",
        ),
        MachineProfileDescriptor(
            name = "emulator-api34",
            cpuCores = 4.0,
            memoryMb = 4096,
            diskMb = 16000,
            hasGpu = false,
            category = "emulator",
        ),
        MachineProfileDescriptor(
            name = "emulator-api35",
            cpuCores = 4.0,
            memoryMb = 6144,
            diskMb = 16000,
            hasGpu = false,
            category = "emulator",
        ),
        MachineProfileDescriptor(
            name = "raspberry-pi-5",
            cpuCores = 4.0,
            memoryMb = 8192,
            diskMb = 64000,
            hasGpu = true,
            category = "sbc",
        ),
        MachineProfileDescriptor(
            name = "jetson-orin",
            cpuCores = 6.0,
            memoryMb = 8192,
            diskMb = 64000,
            hasGpu = true,
            category = "sbc",
        ),
        MachineProfileDescriptor(
            name = "mac-mini-m2",
            cpuCores = 8.0,
            memoryMb = 16384,
            diskMb = 512000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "mac-studio-m2-ultra",
            cpuCores = 24.0,
            memoryMb = 131072,
            diskMb = 2048000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "threadripper-workstation",
            cpuCores = 64.0,
            memoryMb = 262144,
            diskMb = 4096000,
            hasGpu = true,
            category = "local",
        ),
        MachineProfileDescriptor(
            name = "epyc-server",
            cpuCores = 128.0,
            memoryMb = 524288,
            diskMb = 8192000,
            hasGpu = false,
            category = "build",
        ),
    )
}

/** Machine profiles for scheduling capacity: full catalog aggregated from 1 chunk(s). */
public object MachineProfileCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<MachineProfileDescriptor> = MachineProfileChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a machine profile. */
public data class MachineProfileDescriptor(
    public val name: String,
    public val cpuCores: Double,
    public val memoryMb: Int,
    public val diskMb: Int,
    public val hasGpu: Boolean,
    public val category: String,
) {
    init {
        require(name.isNotBlank()) { "MachineProfileDescriptor.name must not be blank" }
        require(cpuCores > 0) { "cpuCores must be > 0" }
    }

    /** Capacity as a resource requirement. */
    public fun capacity(): ResourceRequirement = ResourceRequirement(
        cpuCores = cpuCores,
        memoryMb = memoryMb,
        diskMb = diskMb,
        needsGpu = hasGpu,
        needsNetwork = true,
    )

    /** Recommended worker count for this machine. */
    public val recommendedWorkers: Int get() = cpuCores.toInt().coerceIn(1, 32)
}

/** Lookups over machine profiles. */
public object MachineProfiles {
    /** Profile by name, or null. */
    public fun byName(name: String): MachineProfileDescriptor? =
        MachineProfileCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Profiles of one category. */
    public fun ofCategory(category: String): List<MachineProfileDescriptor> =
        MachineProfileCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Profiles with a GPU. */
    public fun withGpu(): List<MachineProfileDescriptor> =
        MachineProfileCatalog.entries.filter { descriptor -> descriptor.hasGpu }

    /** Smallest profile fitting [requirement], or null. */
    public fun smallestFitting(requirement: ResourceRequirement): MachineProfileDescriptor? =
        MachineProfileCatalog.entries
            .filter { descriptor -> requirement.fitsIn(descriptor.capacity()) }
            .minByOrNull { descriptor -> descriptor.cpuCores * descriptor.memoryMb }
}
