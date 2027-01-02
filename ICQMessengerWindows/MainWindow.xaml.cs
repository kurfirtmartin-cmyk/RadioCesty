using System.Net.Http;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using Supabase.Realtime;
using Supabase.Realtime.PostgresChanges;
using Supabase.Realtime.Socket;

namespace ICQMessengerWindows;

public partial class MainWindow : Window
{
    readonly SupabaseClient _api = new();
    IcqAccount? _account;
    Contact? _selected;
    Client? _realtime;
    RealtimeChannel? _realtimeChannel;
    readonly HashSet<string> _knownMessageIds = new();
    readonly HashSet<string> _handledCallIds = new();
    const int MessagePageSize = 50;
    int _messageOffset;
    bool _hasMoreMessages;
    bool _loadingOlder;
    bool _loadingStatus;

    string AvatarPath => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "ICQMessengerWindows", "avatars.txt");
    readonly string[] AvatarIcons = {"❀","👦","👧","😈","👽","🤖","🐶","🙂"};

    public MainWindow()
    {
        InitializeComponent();
        _ = LoadIcqEmojisAsync();
        Loaded += async (_, _) => await SafeAsync(LoginAsync);
        Closed += (_, _) => StopRealtime();
    }

    async Task SafeAsync(Func<Task> action)
    {
        try { await action(); }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message, "ICQ Messenger"); }
    }

    async Task LoginAsync()
    {
        var login = new LoginWindow { Owner = this };
        if (login.ShowDialog() != true)
        {
            Close();
            return;
        }

        try
        {
            _account = await _api.SignInAsync(login.Email, login.Password);
            AccountText.Text = $"{_account.Nickname} • UIN {_account.Uin}";
            if (login.RememberLogin)
                LoginStore.Save(new SavedLogin { Email = login.Email, Password = login.Password, Nickname = _account.Nickname });
            else
                LoginStore.Clear();
            IcqSounds.Play("login");
            await LoadContactsAsync();
            await StartRealtimeAsync();
        }
        catch (Exception ex)
        {
            System.Windows.MessageBox.Show(ex.Message, "ICQ Messenger – Přihlášení", MessageBoxButton.OK, MessageBoxImage.Error);
            await LoginAsync();
        }
    }

    async Task LoadContactsAsync()
    {
        if (_account is null) return;
        ContactsList.ItemsSource = await _api.LoadContactsAsync(_account);
    }

    async void StatusBox_SelectionChanged(object s, SelectionChangedEventArgs e)
    {
        if (_loadingStatus || _account is null || StatusBox.SelectedItem is not ComboBoxItem item) return;
        _loadingStatus = true;
        try
        {
            var tag = item.Tag?.ToString() ?? "Online";
            await _api.UpdateLastSeenAsync(_account.UserId, tag != "Offline");
        }
        catch { }
        finally { _loadingStatus = false; }
    }

    void Profile_Click(object s, RoutedEventArgs e)
    {
        if (_selected is null) return;
        var avatar = GetAvatar(_selected.Uin);
        System.Windows.MessageBox.Show(
            $"{avatar}\n\n{_selected.Nickname}\nUIN: {_selected.Uin}\nStatus: {_selected.StatusText}",
            "ICQ – Profil",
            MessageBoxButton.OK,
            MessageBoxImage.Information);
    }

    void Settings_Click(object s, RoutedEventArgs e)
    {
        var answer = System.Windows.MessageBox.Show(
            "Nastavení ICQ Messengeru\n\nZapamatované přihlášení lze odstranit tlačítkem Ano.\n\nChceš odstranit uložený e-mail, heslo a nick?",
            "ICQ – Nastavení",
            MessageBoxButton.YesNo,
            MessageBoxImage.Question);
        if (answer == MessageBoxResult.Yes) LoginStore.Clear();
    }

    async void Refresh_Click(object s, RoutedEventArgs e) => await SafeAsync(LoadContactsAsync);

    async void AddContact_Click(object s, RoutedEventArgs e) => await SafeAsync(async () =>
    {
        if (_account is null || string.IsNullOrWhiteSpace(UinBox.Text)) return;
        await _api.AddContactAsync(_account, UinBox.Text.Trim());
        IcqSounds.Play("contact");
        UinBox.Clear();
        await LoadContactsAsync();
    });

    void Avatar_Click(object s, RoutedEventArgs e)
    {
        try
        {
            if (_selected is null) return;
            var current = GetAvatar(_selected.Uin);
            var menu = string.Join("\n", AvatarIcons.Select((x, i) => $"{i + 1}. {x}"));
            var answer = Microsoft.VisualBasic.Interaction.InputBox(
                "Vyber číslo avataru:\n" + menu,
                "ICQ avatar",
                Math.Max(1, Array.IndexOf(AvatarIcons, current) + 1).ToString());

            if (int.TryParse(answer, out var n) && n >= 1 && n <= AvatarIcons.Length)
            {
                SetAvatar(_selected.Uin, AvatarIcons[n - 1]);
                AvatarButton.Content = AvatarIcons[n - 1];
            }
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message); }
    }

    string GetAvatar(string uin)
    {
        try
        {
            if (File.Exists(AvatarPath))
                foreach (var l in File.ReadAllLines(AvatarPath))
                {
                    var p = l.Split('|', 2);
                    if (p.Length == 2 && p[0] == uin) return p[1];
                }
        }
        catch { }
        return AvatarIcons[0];
    }

    void SetAvatar(string uin, string avatar)
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(AvatarPath)!);
            var lines = File.Exists(AvatarPath)
                ? File.ReadAllLines(AvatarPath).Where(x => !x.StartsWith(uin + "|")).ToList()
                : new List<string>();
            lines.Add(uin + "|" + avatar);
            File.WriteAllLines(AvatarPath, lines);
        }
        catch { }
    }

    async void DeleteChat_Click(object s, RoutedEventArgs e) => await SafeAsync(async () =>
    {
        if (_account is null || _selected is null) return;
        if (System.Windows.MessageBox.Show("Opravdu smazat celou konverzaci s tímto kontaktem?", "ICQ Messenger", MessageBoxButton.YesNo, MessageBoxImage.Warning) != MessageBoxResult.Yes) return;
        await _api.DeleteConversationAsync(_account, _selected.UserId);
        _knownMessageIds.Clear();
        _handledCallIds.Clear();
        await LoadMessagesAsync(true);
    });

    async void ContactsList_SelectionChanged(object s, SelectionChangedEventArgs e) => await SafeAsync(async () =>
    {
        _knownMessageIds.Clear();
        _handledCallIds.Clear();
        _selected = ContactsList.SelectedItem as Contact;
        if (_selected is null) return;
        ChatName.Text = _selected.Nickname;
        ChatUin.Text = $"UIN {_selected.Uin} • {_selected.StatusText}";
        AvatarButton.Content = GetAvatar(_selected.Uin);
        ChatAvatar.Text = GetAvatar(_selected.Uin);
        await LoadMessagesAsync(true);
    });

    async Task LoadMessagesAsync(bool initial = false)
    {
        if (_selected is null || _account is null) return;

        if (initial)
        {
            _messageOffset = 0;
            _hasMoreMessages = true;
            MessagesPanel.Children.Clear();
        }

        var messages = await _api.LoadMessagesAsync(_account, _selected.UserId, MessagePageSize, _messageOffset);
        if (messages.Count < MessagePageSize) _hasMoreMessages = false;
        _messageOffset += messages.Count;

        if (initial)
        {
            _knownMessageIds.Clear();
            _handledCallIds.Clear();
            foreach (var m in messages)
            {
                _knownMessageIds.Add(m.Id);
                if (m.Text.StartsWith("ICQ_CALL|", StringComparison.OrdinalIgnoreCase)) _handledCallIds.Add(m.Id);
            }
        }

        foreach (var m in messages)
        {
            if (m.Text.StartsWith("ICQ_CALL|", StringComparison.OrdinalIgnoreCase)) continue;
            AddMessageBubble(m);
        }

        if (initial) MessagesScroll.ScrollToEnd();
    }

    void AddMessageBubble(MessageItem m)
    {
        if (_account is null) return;
        bool right = m.SenderId == _account.UserId;

        var time = m.CreatedAt == default ? "" : m.CreatedAt.ToLocalTime().ToString("HH:mm");
        var wrap = new StackPanel();

        var body = new TextBlock
        {
            Text = m.Text,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(11, 8, 11, 2),
            FontSize = 14
        };
        wrap.Children.Add(body);

        var stamp = new TextBlock
        {
            Text = time,
            FontSize = 9,
            Foreground = new SolidColorBrush(Color.FromRgb(115, 130, 112)),
            Margin = new Thickness(11, 0, 11, 7),
            HorizontalAlignment = right ? HorizontalAlignment.Right : HorizontalAlignment.Left
        };
        wrap.Children.Add(stamp);

        MessagesPanel.Children.Add(new Border
        {
            Child = wrap,
            Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(right ? "#E1F4D6" : "#F2F4F0")),
            BorderBrush = new SolidColorBrush((Color)ColorConverter.ConvertFromString(right ? "#B7D9A6" : "#D9DED6")),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(8),
            MaxWidth = 570,
            HorizontalAlignment = right ? HorizontalAlignment.Right : HorizontalAlignment.Left,
            Margin = new Thickness(4, 3, 4, 3)
        });
    }

    async void MessagesScroll_ScrollChanged(object sender, ScrollChangedEventArgs e)
    {
        if (_loadingOlder || !_hasMoreMessages || _selected is null || _account is null) return;
        if (e.VerticalOffset > 20) return;

        _loadingOlder = true;
        try
        {
            var oldHeight = MessagesScroll.ExtentHeight;
            var older = await _api.LoadMessagesAsync(_account, _selected.UserId, MessagePageSize, _messageOffset);
            if (older.Count < MessagePageSize) _hasMoreMessages = false;
            _messageOffset += older.Count;

            foreach (var m in older)
            {
                if (m.Text.StartsWith("ICQ_CALL|", StringComparison.OrdinalIgnoreCase)) continue;
                AddMessageBubble(m);
            }

            MessagesScroll.UpdateLayout();
            MessagesScroll.ScrollToVerticalOffset(Math.Max(0, MessagesScroll.ExtentHeight - oldHeight + 20));
        }
        catch { }
        finally { _loadingOlder = false; }
    }

    async Task StartRealtimeAsync()
    {
        if (_account is null) return;

        try
        {
            StopRealtime();

            var options = new ClientOptions
            {
                Parameters = new SocketOptionsParameters
                {
                    ApiKey = "sb_publishable_guzXR064AmDrIF1Qwlb3DA_SFHT02KB"
                }
            };

            _realtime = new Client("wss://zzqkqwrbrxfhpkqhuvjl.supabase.co/realtime/v1", options);
            _realtime.SetAuth(_api.AccessToken);
            await _realtime.ConnectAsync();

            _realtimeChannel = _realtime.Channel("realtime", "public", "messages");
            _realtimeChannel.OnPostgresChange(
                (_, _) => _ = Dispatcher.InvokeAsync(async () => await HandleRealtimeInsertAsync()),
                PostgresChangesOptions.ListenType.Inserts,
                new PostgresChangesFilter { Schema = "public", Table = "messages" });

            await _realtimeChannel.Subscribe();
        }
        catch
        {
            // The chat remains usable through normal REST calls if Realtime is temporarily unavailable.
        }
    }

    async Task HandleRealtimeInsertAsync()
    {
        if (_account is null || _selected is null) return;

        try
        {
            var messages = await _api.LoadMessagesAsync(_account, _selected.UserId);
            var newMessages = messages.Where(m => !_knownMessageIds.Contains(m.Id)).ToList();

            foreach (var m in newMessages)
            {
                _knownMessageIds.Add(m.Id);

                if (m.Text.StartsWith("ICQ_CALL|jitsi|", StringComparison.OrdinalIgnoreCase) &&
                    m.SenderId != _account.UserId &&
                    _handledCallIds.Add(m.Id))
                {
                    var parts = m.Text.Split('|');
                    if (parts.Length >= 4 && !string.IsNullOrWhiteSpace(parts[3]))
                        OpenJitsiRoom(parts[3]);
                }
            }

            if (newMessages.Count > 0)
            {
                if (newMessages.Any(m => m.SenderId != _account.UserId)) IcqSounds.Play("message");
                await LoadMessagesAsync(false);
            }
        }
        catch { }
    }

    void StopRealtime()
    {
        try
        {
            if (_realtime is not null)
            {
                if (_realtimeChannel is not null)
                    _realtime.Remove(_realtimeChannel);
                _realtime.Disconnect();
            }
        }
        catch { }

        _realtimeChannel = null;
        _realtime = null;
    }

    async void Send_Click(object s, RoutedEventArgs e) => await SafeAsync(SendMessageAsync);

    async void MessageBox_KeyDown(object s, KeyEventArgs e)
    {
        if (e.Key == Key.Enter)
        {
            e.Handled = true;
            await SafeAsync(SendMessageAsync);
        }
    }

    async Task SendMessageAsync()
    {
        if (_account is null || _selected is null || string.IsNullOrWhiteSpace(MessageBox.Text)) return;
        var t = MessageBox.Text.Trim();
        MessageBox.Clear();
        await _api.SendMessageAsync(_account, _selected.UserId, t);
        _messageOffset = 0;
        await LoadMessagesAsync(true);
    }

    async Task LoadIcqEmojisAsync()
    {
        EmojiPanel.Children.Clear();

        // Real individual ICQ 6.x Kolobok GIFs.
        // Do NOT crop a screenshot/sprite sheet: every button gets its own emoticon image.
        var emojis = new (string file, string code)[]
        {
            ("air_kiss.gif", ":-*"), ("bad.gif", ":("), ("biggrin.gif", ":D"),
            ("blum1.gif", ":-)"), ("blush.gif", ":-["),
            ("bomb.gif", "@="), ("bye2.gif", ":-h"), ("cool.gif", "8-)"),
            ("cray.gif", ":'("), ("crazy.gif", ":-@"), ("dance.gif", ":-D"),
            ("diablo.gif", "]:->"), ("drinks.gif", "*DRINK*"), ("gamer.gif", ":-)"),
            ("girl_angel.gif", "O:-)"), ("give_heart.gif", "*IN LOVE*"),
            ("give_rose.gif", "@}->--"), ("good.gif", ":-)"), ("hang1.gif", ":-!"),
            ("hi.gif", ":-h"), ("ireful.gif", ":-|"), ("i_am_so_happy.gif", ":-))"),
            ("kiss.gif", "*KISSED*"), ("kiss3.gif", "*KISSING*"), ("lol.gif", "=))"),
            ("mad.gif", ":-@"), ("man_in_love.gif", "*IN LOVE*"), ("mocking.gif", ":-P"),
            ("music.gif", ":-D"), ("nea.gif", ":-/"), ("pardon.gif", ":-$"),
            ("rofl.gif", "=))"), ("sad.gif", ":-("), ("scratch_one-s_head.gif", ":-?"),
            ("shok.gif", "=-O"), ("shout.gif", ">:O"), ("smile.gif", ":)"),
            ("sorry.gif", ":-S"), ("unknown.gif", ":-o"), ("wacko1.gif", ":-X"),
            ("wink.gif", ";-)"), ("yahoo.gif", ":-D"), ("yes.gif", ":-)")
        };

        const string baseUrl = "https://www.en.kolobok.us/smiles/icq/";
        using var http = new HttpClient();

        var loaded = await Task.WhenAll(emojis.Select(async e =>
        {
            try
            {
                var bytes = await http.GetByteArrayAsync(baseUrl + e.file);
                using var ms = new MemoryStream(bytes);
                var image = new BitmapImage();
                image.BeginInit();
                image.CacheOption = BitmapCacheOption.OnLoad;
                image.StreamSource = ms;
                image.EndInit();
                image.Freeze();
                return (ok: true, file: e.file, code: e.code, image: image);
            }
            catch
            {
                return (ok: false, file: e.file, code: e.code, image: (BitmapImage?)null);
            }
        }));

        foreach (var e in loaded)
        {
            if (!e.ok || e.image is null) continue;

            var button = new Button
            {
                Width = 42,
                Height = 42,
                Padding = new Thickness(1),
                Margin = new Thickness(1, 0, 1, 0),
                Background = Brushes.Transparent,
                BorderBrush = Brushes.Transparent,
                Tag = e.code,
                ToolTip = e.code
            };
            button.Click += Emoji_Click;
            button.Content = new Image
            {
                Source = e.image,
                Width = 34,
                Height = 34,
                Stretch = Stretch.Uniform
            };
            EmojiPanel.Children.Add(button);
        }

        // If the web set cannot be reached, show text shortcuts instead of an empty bar.
        if (EmojiPanel.Children.Count == 0)
        {
            foreach (var e in emojis.Take(16))
            {
                var button = new Button
                {
                    Content = e.code,
                    Tag = e.code,
                    Width = 52,
                    Height = 34,
                    Margin = new Thickness(2, 0, 2, 0),
                    Padding = new Thickness(2)
                };
                button.Click += Emoji_Click;
                EmojiPanel.Children.Add(button);
            }
        }
    }

    void Emoji_Click(object s, RoutedEventArgs e)
    {
        try
        {
            if (s is Button b) MessageBox.Text += b.Tag?.ToString() ?? "";
            MessageBox.Focus();
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message); }
    }

    async void Video_Click(object s, RoutedEventArgs e)
    {
        if (_selected is null || _account is null) return;
        try
        {
            var session = Guid.NewGuid().ToString();
            var a = new[] { _account.Uin, _selected.Uin }.OrderBy(x => x, StringComparer.Ordinal).ToArray();
            var room = $"ICQ-{a[0]}-{a[1]}-{session.Replace("-", "")}";
            await _api.SendMessageAsync(_account, _selected.UserId, $"ICQ_CALL|jitsi|{session}|{room}");
            IcqSounds.Play("contact");
            OpenJitsiRoom(room);
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message, "Videohovor", MessageBoxButton.OK, MessageBoxImage.Error); }
    }

    static void OpenJitsiRoom(string room)
    {
        Process.Start(new ProcessStartInfo($"https://meet.ffmuc.net/{Uri.EscapeDataString(room)}") { UseShellExecute = true });
    }

    async void Logout_Click(object s, RoutedEventArgs e)
    {
        try
        {
            IcqSounds.Play("logout");
            StopRealtime();
            _api.SignOut();
            _account = null;
            _selected = null;
            AccountText.Text = "Nepřihlášen";
            ContactsList.ItemsSource = null;
            MessagesPanel.Children.Clear();
            await LoginAsync();
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message); }
    }
}

public sealed class LoginWindow : Window
{
    readonly TextBox emailBox = new();
    readonly PasswordBox passwordBox = new();
    readonly CheckBox rememberBox = new();
    readonly TextBlock rememberedNick = new();
    readonly TextBlock errorText = new();

    public string Email => emailBox.Text.Trim();
    public string Password => passwordBox.Password;
    public bool RememberLogin => rememberBox.IsChecked == true;

    public LoginWindow()
    {
        Title = "ICQ Messenger – Přihlášení";
        Width = 430;
        Height = 470;
        ResizeMode = ResizeMode.NoResize;
        WindowStartupLocation = WindowStartupLocation.CenterOwner;
        Background = new SolidColorBrush(Color.FromRgb(238, 248, 234));
        FontFamily = new FontFamily("Segoe UI");

        var root = new Grid();
        root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(118) });
        root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(58) });

        var head = new Border
        {
            Background = new LinearGradientBrush(Color.FromRgb(42, 178, 71), Color.FromRgb(21, 132, 47), 90),
            Padding = new Thickness(22, 16, 22, 14)
        };
        var h = new StackPanel();
        h.Children.Add(new TextBlock { Text = "❀", FontSize = 43, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center });
        h.Children.Add(new TextBlock { Text = "ICQ Messenger", FontSize = 22, FontWeight = FontWeights.Bold, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center });
        h.Children.Add(new TextBlock { Text = "Vítej zpět!", FontSize = 12, Foreground = Brushes.White, HorizontalAlignment = HorizontalAlignment.Center });
        head.Child = h;
        Grid.SetRow(head, 0);
        root.Children.Add(head);

        var form = new StackPanel { Margin = new Thickness(35, 25, 35, 15) };
        form.Children.Add(new TextBlock { Text = "PŘIHLÁŠENÍ", FontSize = 15, FontWeight = FontWeights.Bold, Foreground = new SolidColorBrush(Color.FromRgb(28, 121, 49)), Margin = new Thickness(0,0,0,12) });

        form.Children.Add(new TextBlock { Text = "E-mail", FontSize = 12, Foreground = Brushes.DimGray });
        emailBox.Height = 36; emailBox.Padding = new Thickness(9, 5, 9, 5); emailBox.Margin = new Thickness(0, 4, 0, 12);
        form.Children.Add(emailBox);

        form.Children.Add(new TextBlock { Text = "Heslo", FontSize = 12, Foreground = Brushes.DimGray });
        passwordBox.Height = 36; passwordBox.Padding = new Thickness(9, 5, 9, 5); passwordBox.Margin = new Thickness(0, 4, 0, 5);
        form.Children.Add(passwordBox);

        var saved = LoginStore.Load();
        emailBox.Text = saved.Email;
        passwordBox.Password = saved.Password;
        rememberBox.Content = "Zapamatovat e-mail, heslo a nick";
        rememberBox.FontSize = 12;
        rememberBox.Foreground = Brushes.DimGray;
        rememberBox.IsChecked = !string.IsNullOrWhiteSpace(saved.Email) && !string.IsNullOrWhiteSpace(saved.Password);
        form.Children.Add(rememberBox);

        rememberedNick.Text = string.IsNullOrWhiteSpace(saved.Nickname) ? "" : $"Uložený nick: {saved.Nickname}";
        rememberedNick.FontSize = 11;
        rememberedNick.Foreground = Brushes.Gray;
        rememberedNick.Margin = new Thickness(20, 2, 0, 0);
        form.Children.Add(rememberedNick);

        errorText.Foreground = Brushes.Firebrick;
        errorText.FontSize = 11;
        form.Children.Add(errorText);

        var hint = new TextBlock
        {
            Text = "Použij stejné přihlašovací údaje jako v Android ICQ Messengeru.",
            FontSize = 11,
            Foreground = Brushes.Gray,
            TextWrapping = TextWrapping.Wrap,
            Margin = new Thickness(0, 10, 0, 0)
        };
        form.Children.Add(hint);

        Grid.SetRow(form, 1);
        root.Children.Add(form);

        var buttons = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(20, 10, 20, 10) };
        var cancel = new Button { Content = "Zrušit", Width = 82, Height = 34, Margin = new Thickness(0,0,8,0) };
        cancel.Click += (_, _) => { DialogResult = false; Close(); };

        var login = new Button
        {
            Content = "Přihlásit",
            Width = 105,
            Height = 34,
            FontWeight = FontWeights.SemiBold,
            Background = new SolidColorBrush(Color.FromRgb(227, 247, 217)),
            BorderBrush = new SolidColorBrush(Color.FromRgb(113, 166, 93))
        };
        login.Click += Login_Click;
        passwordBox.KeyDown += (_, e) => { if (e.Key == Key.Enter) Login_Click(login, e); };

        buttons.Children.Add(cancel);
        buttons.Children.Add(login);
        Grid.SetRow(buttons, 2);
        root.Children.Add(buttons);

        Content = root;
    }

    async void Login_Click(object? sender, RoutedEventArgs e)
    {
        if (string.IsNullOrWhiteSpace(Email) || string.IsNullOrWhiteSpace(Password))
        {
            errorText.Text = "Vyplň e-mail i heslo.";
            return;
        }

        DialogResult = true;
        Close();
    }
}

public record Contact(string UserId, string Uin, string Nickname, string StatusText);
public record MessageItem(string Id, string SenderId, string Text, DateTime CreatedAt);
public sealed class IcqAccount
{
    public string UserId { get; init; } = "";
    public string Uin { get; init; } = "";
    public string Nickname { get; init; } = "";
    public string AccessToken { get; init; } = "";
    public string RefreshToken { get; init; } = "";
}
