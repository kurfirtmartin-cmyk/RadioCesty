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
        await LoadMessagesAsync(true);
    });

    async Task LoadMessagesAsync(bool initial = false)
    {
        if (_selected is null || _account is null) return;

        var messages = await _api.LoadMessagesAsync(_account, _selected.UserId);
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
        MessagesPanel.Children.Clear();

        foreach (var m in messages)
        {
            // Jitsi call handshakes are technical messages, not chat messages.
            if (m.Text.StartsWith("ICQ_CALL|", StringComparison.OrdinalIgnoreCase)) continue;

            bool right = m.SenderId == _account.UserId;
            var tb = new TextBlock
            {
                Text = m.Text,
                TextWrapping = TextWrapping.Wrap,
                Margin = new Thickness(10),
                FontSize = 14
            };

            MessagesPanel.Children.Add(new Border
            {
                Child = tb,
                Background = new SolidColorBrush((Color)ColorConverter.ConvertFromString(right ? "#E3F7D8" : "#F2F2F2")),
                CornerRadius = new CornerRadius(8),
                MaxWidth = 520,
                HorizontalAlignment = right ? HorizontalAlignment.Right : HorizontalAlignment.Left,
                Margin = new Thickness(4)
            });
        }

        MessagesScroll.ScrollToEnd();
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
        await LoadMessagesAsync(false);
    }

    async Task LoadIcqEmojisAsync()
    {
        EmojiPanel.Children.Clear();

        // Classic ICQ/Kolobok sprite sheet. The previous embedded blob was corrupt,
        // which caused the whole emoji bar to disappear because the exception was swallowed.
        const string sheetUrl = "https://papik.pro/grafic/uploads/posts/2023-04/1682827601_papik-pro-p-rofl-smail-iz-aski-png-48.png";
        try
        {
            using var http = new HttpClient();
            var bytes = await http.GetByteArrayAsync(sheetUrl);

            using var ms = new MemoryStream(bytes);
            var source = new BitmapImage();
            source.BeginInit();
            source.CacheOption = BitmapCacheOption.OnLoad;
            source.StreamSource = ms;
            source.EndInit();
            source.Freeze();

            // The classic sheet is arranged as an 8 × 8 grid.
            const int columns = 8;
            const int rows = 8;
            int cellW = Math.Max(1, source.PixelWidth / columns);
            int cellH = Math.Max(1, source.PixelHeight / rows);

            var codes = new[]
            {
                ":)", ":(", ";)", ":D", ":-P", ":-O", "8-)", ":-X",
                ":-/", ":-@", ":-*", "<3", ":-|", ":-S", ":-$", ":-!",
                ">:)", "O:-)", ":'(", "=))", "xD", "XD", ":3", ":*",
                ":-[", ":-]", ":-<", ":-{", ":-}", ":-C", ":-Q", ":-T",
                ":-J", ":-W", ":-K", ":-B", ":-M", ":-N", ":-Y", ":-U",
                ":-H", ":-G", ":-F", ":-E", ":-R", ":-A", ":-Z", ":-0",
                ":-1", ":-2", ":-3", ":-4", ":-5", ":-6", ":-7", ":-8",
                ":-9", "^_^", "^^", "-_-", "O_O", "T_T", "8-D", ":-)"
            };

            for (int i = 0; i < columns * rows; i++)
            {
                int col = i % columns;
                int row = i / columns;

                var rect = new Int32Rect(
                    col * cellW,
                    row * cellH,
                    Math.Min(cellW, source.PixelWidth - col * cellW),
                    Math.Min(cellH, source.PixelHeight - row * cellH));

                var crop = new CroppedBitmap(source, rect);
                crop.Freeze();

                var button = new Button
                {
                    Width = 42,
                    Height = 42,
                    Padding = new Thickness(1),
                    Margin = new Thickness(1, 0, 1, 0),
                    Background = Brushes.Transparent,
                    BorderBrush = Brushes.Transparent,
                    Tag = codes[i]
                };
                button.Click += Emoji_Click;
                button.Content = new Image
                {
                    Source = crop,
                    Width = 34,
                    Height = 34,
                    Stretch = Stretch.Uniform
                };
                EmojiPanel.Children.Add(button);
            }
        }
        catch
        {
            // Never leave the bar empty: use a classic ICQ text-code fallback.
            var fallback = new[] { ":)", ":D", ";)", ":-P", ":-(", ":-O", "8-)", ":-X", ":-/", ":-@", ":-*", "<3", ":-|", ":-S", ":-$", "O:-)" };
            foreach (var code in fallback)
            {
                var button = new Button
                {
                    Content = code,
                    Tag = code,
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
public record MessageItem(string Id, string SenderId, string Text);
public sealed class IcqAccount
{
    public string UserId { get; init; } = "";
    public string Uin { get; init; } = "";
    public string Nickname { get; init; } = "";
    public string AccessToken { get; init; } = "";
    public string RefreshToken { get; init; } = "";
}
