package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.Role

/**
 * Element vocabulary of this frontend: the common WPF/UWP/MAUI controls
 * mapped to shared IR kinds. Elements outside the table are not dropped:
 * they become `xaml.<kebab-name>` nodes with a `xaml.unknown-element`
 * warning, children included. `StackPanel` is absent here because its kind
 * depends on `Orientation` (column by default, row when horizontal).
 */
internal val ELEMENT_KINDS: Map<String, NodeKind> = mapOf(
    // Roots and layout containers.
    "Window" to NodeKinds.Scaffold,
    "Page" to NodeKinds.Scaffold,
    "ContentPage" to NodeKinds.Scaffold,
    "UserControl" to NodeKinds.Box,
    "ContentView" to NodeKinds.Box,
    "ContentControl" to NodeKinds.Box,
    "Border" to NodeKinds.Surface,
    "Frame" to NodeKinds.Surface,
    "Card" to NodeKinds.Card,
    "Grid" to NodeKinds.Grid,
    "UniformGrid" to NodeKinds.Grid,
    "Canvas" to NodeKinds.Stack,
    "AbsoluteLayout" to NodeKinds.Stack,
    "WrapPanel" to NodeKinds.Row,
    "FlexLayout" to NodeKinds.Row,
    "DockPanel" to NodeKinds.Box,
    "RelativePanel" to NodeKinds.Box,
    "Viewbox" to NodeKinds.Box,
    "ViewBox" to NodeKinds.Box,
    "ScrollViewer" to NodeKinds.Scroll,
    "ScrollView" to NodeKinds.Scroll,
    "ListView" to NodeKinds.List,
    "ListBox" to NodeKinds.List,
    "CollectionView" to NodeKinds.List,
    "ItemsControl" to NodeKinds.List,
    "TreeView" to NodeKinds.List,
    "CarouselView" to NodeKinds.List,
    "Separator" to NodeKinds.Divider,
    "BoxView" to NodeKinds.Divider,
    "GridSplitter" to NodeKinds.Divider,
    // Content.
    "TextBlock" to NodeKinds.Text,
    "Label" to NodeKinds.Text,
    "RichTextBlock" to NodeKinds.Text,
    "Run" to NodeKinds.Text,
    "Span" to NodeKinds.Text,
    "Image" to NodeKinds.Image,
    "Rectangle" to NodeKinds.Surface,
    "Ellipse" to NodeKinds.Surface,
    "ProgressBar" to NodeKinds.Progress,
    "ProgressRing" to NodeKinds.Progress,
    "ActivityIndicator" to NodeKinds.Progress,
    // Interactive controls.
    "Button" to NodeKinds.Button,
    "HyperlinkButton" to NodeKinds.Button,
    "ToggleButton" to NodeKinds.Button,
    "RepeatButton" to NodeKinds.Button,
    "AppBarButton" to NodeKinds.Button,
    "TextBox" to NodeKinds.TextField,
    "PasswordBox" to NodeKinds.TextField,
    "AutoSuggestBox" to NodeKinds.TextField,
    "SearchBox" to NodeKinds.TextField,
    "NumberBox" to NodeKinds.TextField,
    "Entry" to NodeKinds.TextField,
    "Editor" to NodeKinds.TextField,
    "CheckBox" to NodeKinds.Checkbox,
    "RadioButton" to NodeKinds.Radio,
    "ToggleSwitch" to NodeKinds.Switch,
    "Switch" to NodeKinds.Switch,
    "Slider" to NodeKinds.Slider,
    "Stepper" to NodeKinds.Slider,
    "TabItem" to NodeKinds.Tab,
    "ContentDialog" to NodeKinds.Dialog,
    "StatusBar" to NodeKinds.BottomBar,
    // Known controls without a shared kind: namespaced, no warning.
    "ComboBox" to NodeKind("xaml.combo-box"),
    "Picker" to NodeKind("xaml.picker"),
    "DatePicker" to NodeKind("xaml.date-picker"),
    "CalendarDatePicker" to NodeKind("xaml.date-picker"),
    "TimePicker" to NodeKind("xaml.time-picker"),
    "TabControl" to NodeKind("xaml.tab-control"),
    "Expander" to NodeKind("xaml.expander"),
    "DataGrid" to NodeKind("xaml.data-grid"),
    "Menu" to NodeKind("xaml.menu"),
    "MenuItem" to NodeKind("xaml.menu-item"),
    "ToolBar" to NodeKind("xaml.tool-bar"),
    "NavigationView" to NodeKind("xaml.navigation-view"),
    "SplitView" to NodeKind("xaml.split-view"),
    "Flyout" to NodeKind("xaml.flyout"),
    "Path" to NodeKind("xaml.path"),
    "Line" to NodeKind("xaml.line"),
    "MediaElement" to NodeKind("xaml.media"),
    "WebView" to NodeKind("xaml.web-view"),
    "RatingControl" to NodeKind("xaml.rating"),
    "Thumb" to NodeKind("xaml.thumb"),
)

/** Accessibility role per shared kind; kinds absent here get no role. */
internal val KIND_ROLES: Map<NodeKind, Role> = mapOf(
    NodeKinds.Button to Role.BUTTON,
    NodeKinds.Checkbox to Role.CHECKBOX,
    NodeKinds.Switch to Role.SWITCH,
    NodeKinds.Radio to Role.RADIO_BUTTON,
    NodeKinds.Slider to Role.SLIDER,
    NodeKinds.TextField to Role.TEXT_FIELD,
    NodeKinds.Image to Role.IMAGE,
    NodeKinds.Progress to Role.PROGRESS_BAR,
    NodeKinds.Tab to Role.TAB,
    NodeKinds.Column to Role.CONTAINER,
    NodeKinds.Row to Role.CONTAINER,
    NodeKinds.Box to Role.CONTAINER,
    NodeKinds.Stack to Role.CONTAINER,
    NodeKinds.Grid to Role.CONTAINER,
    NodeKinds.Scroll to Role.CONTAINER,
    NodeKinds.List to Role.CONTAINER,
    NodeKinds.Surface to Role.CONTAINER,
    NodeKinds.Card to Role.CONTAINER,
    NodeKinds.Scaffold to Role.CONTAINER,
)

/**
 * Event attributes that become dispatchable actions. The handler is never
 * executed (there is no code-behind in a preview); dispatching marks the
 * session state and re-evaluates, see `XamlFrontend`.
 */
internal val EVENT_ATTRIBUTES: Set<String> = setOf(
    "Click",
    "Checked",
    "Unchecked",
    "Toggled",
    "TextChanged",
    "SelectionChanged",
    "ValueChanged",
    "Loaded",
    "Tapped",
    "DoubleTapped",
    "PointerPressed",
    "PointerReleased",
    "KeyDown",
    "GotFocus",
    "LostFocus",
)

/** Kinds whose checked state a dispatch toggles in the session. */
internal val TOGGLE_KINDS: Set<NodeKind> = setOf(
    NodeKinds.Checkbox,
    NodeKinds.Radio,
    NodeKinds.Switch,
)
