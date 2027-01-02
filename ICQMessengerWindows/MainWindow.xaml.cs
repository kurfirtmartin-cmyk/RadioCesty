using System.Diagnostics;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;
using System.Windows.Media;
using System.IO;
namespace ICQMessengerWindows;
public partial class MainWindow:Window{
 readonly SupabaseClient _api=new(); IcqAccount? _account; Contact? _selected;
 string AvatarPath=>Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData),"ICQMessengerWindows","avatars.txt");
 readonly string[] AvatarIcons={"🌼","👦","👧","😈","👽","🤖","🐶","🙂"};
 public MainWindow(){InitializeComponent();Loaded+=async(_,_)=>await SafeAsync(LoginAsync);}
 async Task SafeAsync(Func<Task> action){try{await action();}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message,"ICQ Messenger");}}
 async Task LoginAsync(){var email=Microsoft.VisualBasic.Interaction.InputBox("E-mail","ICQ Messenger – přihlášení","");if(string.IsNullOrWhiteSpace(email)){Close();return;}var pass=Microsoft.VisualBasic.Interaction.InputBox("Heslo","ICQ Messenger – přihlášení","");if(string.IsNullOrWhiteSpace(pass)){Close();return;}try{_account=await _api.SignInAsync(email,pass);AccountText.Text=$"{_account.Nickname} • UIN {_account.Uin}";await LoadContactsAsync();}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message,"ICQ Messenger");Close();}}
 async Task LoadContactsAsync(){if(_account is null)return;ContactsList.ItemsSource=await _api.LoadContactsAsync(_account);}
 async void Refresh_Click(object s,RoutedEventArgs e)=>await SafeAsync(LoadContactsAsync);
 async void AddContact_Click(object s,RoutedEventArgs e){await SafeAsync(async()=>{if(_account is null||string.IsNullOrWhiteSpace(UinBox.Text))return;await _api.AddContactAsync(_account,UinBox.Text.Trim());UinBox.Clear();await LoadContactsAsync();});}
 void Avatar_Click(object s,RoutedEventArgs e){try{if(_selected is null)return;var current=GetAvatar(_selected.Uin);var menu=string.Join("\n",AvatarIcons.Select((x,i)=>$"{i+1}. {x}"));var answer=Microsoft.VisualBasic.Interaction.InputBox("Vyber číslo avataru:\n"+menu,"ICQ avatar",Math.Max(1,Array.IndexOf(AvatarIcons,current)+1).ToString());if(int.TryParse(answer,out var n)&&n>=1&&n<=AvatarIcons.Length){SetAvatar(_selected.Uin,AvatarIcons[n-1]);AvatarButton.Content=AvatarIcons[n-1];}}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message);}}
 string GetAvatar(string uin){try{if(File.Exists(AvatarPath))foreach(var l in File.ReadAllLines(AvatarPath)){var p=l.Split('|',2);if(p.Length==2&&p[0]==uin)return p[1];}}catch{}return AvatarIcons[0];}
 void SetAvatar(string uin,string avatar){try{Directory.CreateDirectory(Path.GetDirectoryName(AvatarPath)!);var lines=File.Exists(AvatarPath)?File.ReadAllLines(AvatarPath).Where(x=>!x.StartsWith(uin+"|")).ToList():new List<string>();lines.Add(uin+"|"+avatar);File.WriteAllLines(AvatarPath,lines);}catch{}}
 async void DeleteChat_Click(object s,RoutedEventArgs e)=>await SafeAsync(async()=>{if(_account is null||_selected is null)return;if(System.Windows.MessageBox.Show("Opravdu smazat celou konverzaci s tímto kontaktem?","ICQ Messenger",MessageBoxButton.YesNo,MessageBoxImage.Warning)!=MessageBoxResult.Yes)return;await _api.DeleteConversationAsync(_account,_selected.UserId);await LoadMessagesAsync();});
 async void ContactsList_SelectionChanged(object s,SelectionChangedEventArgs e)=>await SafeAsync(async()=>{_selected=ContactsList.SelectedItem as Contact;if(_selected is null)return;ChatName.Text=_selected.Nickname;ChatUin.Text=$"UIN {_selected.Uin} • {_selected.StatusText}";AvatarButton.Content=GetAvatar(_selected.Uin);await LoadMessagesAsync();});
 async Task LoadMessagesAsync(){if(_selected is null||_account is null)return;var messages=await _api.LoadMessagesAsync(_account,_selected.UserId);MessagesPanel.Children.Clear();foreach(var m in messages){bool right=m.SenderId==_account.UserId;var tb=new TextBlock{Text=m.Text,TextWrapping=TextWrapping.Wrap,Margin=new Thickness(10),FontSize=14};MessagesPanel.Children.Add(new Border{Child=tb,Background=new SolidColorBrush((Color)ColorConverter.ConvertFromString(right?"#E3F7D8":"#F2F2F2")),CornerRadius=new CornerRadius(8),MaxWidth=520,HorizontalAlignment=right?HorizontalAlignment.Right:HorizontalAlignment.Left,Margin=new Thickness(4)});}MessagesScroll.ScrollToEnd();}
 async void Send_Click(object s,RoutedEventArgs e)=>await SafeAsync(SendMessageAsync);
 async void MessageBox_KeyDown(object s,KeyEventArgs e){if(e.Key==Key.Enter){e.Handled=true;await SafeAsync(SendMessageAsync);}}
 async Task SendMessageAsync(){if(_account is null||_selected is null||string.IsNullOrWhiteSpace(MessageBox.Text))return;var t=MessageBox.Text.Trim();MessageBox.Clear();await _api.SendMessageAsync(_account,_selected.UserId,t);await LoadMessagesAsync();}
 void Emoji_Click(object s,RoutedEventArgs e){try{if(s is Button b)MessageBox.Text+=b.Content?.ToString();MessageBox.Focus();}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message);}}
 void Video_Click(object s,RoutedEventArgs e){try{if(_selected is null||_account is null)return;var room=$"icq-{Math.Abs(HashCode.Combine(_account.UserId,_selected.UserId))}";Process.Start(new ProcessStartInfo($"https://meet.ffmuc.net/{room}"){UseShellExecute=true});}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message);}}
 void Logout_Click(object s,RoutedEventArgs e){try{_api.SignOut();_account=null;_selected=null;AccountText.Text="Nepřihlášen";ContactsList.ItemsSource=null;MessagesPanel.Children.Clear();}catch(Exception ex){System.Windows.MessageBox.Show(ex.Message);}}
}
public record Contact(string UserId,string Uin,string Nickname,string StatusText);
public record MessageItem(string Id,string SenderId,string Text);
public sealed class IcqAccount{public string UserId{get;init;}="";public string Uin{get;init;}="";public string Nickname{get;init;}="";public string AccessToken{get;init;}="";public string RefreshToken{get;init;}="";}
