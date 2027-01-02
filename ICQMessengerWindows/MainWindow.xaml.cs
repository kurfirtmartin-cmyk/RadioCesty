using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;

namespace ICQMessengerWindows;

public partial class MainWindow : Window
{
    readonly SupabaseClient _api = new();
    IcqAccount? _account;
    Contact? _selected;

    string AvatarPath => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "ICQMessengerWindows", "avatars.txt");
    readonly string[] AvatarIcons = {"❀","👦","👧","😈","👽","🤖","🐶","🙂"};

    public MainWindow()
    {
        InitializeComponent();
        Loaded += async (_, _) => await SafeAsync(LoginAsync);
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
            await LoadContactsAsync();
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
        await LoadMessagesAsync();
    });

    async void ContactsList_SelectionChanged(object s, SelectionChangedEventArgs e) => await SafeAsync(async () =>
    {
        _selected = ContactsList.SelectedItem as Contact;
        if (_selected is null) return;
        ChatName.Text = _selected.Nickname;
        ChatUin.Text = $"UIN {_selected.Uin} • {_selected.StatusText}";
        AvatarButton.Content = GetAvatar(_selected.Uin);
        await LoadMessagesAsync();
    });

    async Task LoadMessagesAsync()
    {
        if (_selected is null || _account is null) return;

        var messages = await _api.LoadMessagesAsync(_account, _selected.UserId);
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
        await LoadMessagesAsync();
    }

    void Emoji_Click(object s, RoutedEventArgs e)
    {
        try
        {
            if (s is Button b) MessageBox.Text += b.Content?.ToString();
            MessageBox.Focus();
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message); }
    }

    void Video_Click(object s, RoutedEventArgs e)
    {
        try
        {
            if (_selected is null || _account is null) return;
            var room = $"icq-{Math.Abs(HashCode.Combine(_account.UserId, _selected.UserId))}";
            Process.Start(new ProcessStartInfo($"https://meet.ffmuc.net/{room}") { UseShellExecute = true });
        }
        catch (Exception ex) { System.Windows.MessageBox.Show(ex.Message); }
    }

    async void Logout_Click(object s, RoutedEventArgs e)
    {
        try
        {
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
    readonly TextBlock errorText = new();

    public string Email => emailBox.Text.Trim();
    public string Password => passwordBox.Password;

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
        passwordBox.Height = 36; passwordBox.Padding = new Thickness(9, 5, 9, 5); passwordBox.Margin = new Thickness(0, 4, 0, 10);
        form.Children.Add(passwordBox);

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
