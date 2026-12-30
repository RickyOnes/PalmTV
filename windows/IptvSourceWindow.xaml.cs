using System;
using System.Collections.ObjectModel;
using System.ComponentModel;
using System.Linq;
using System.Windows;

namespace PalmTVDesktop;



















public partial class IptvSourceWindow : Window
{
    
    
    
    
    
    
    
    
    
    
    public sealed class Row : INotifyPropertyChanged
    {
        int _index;
        string _name = "";
        string _url = "";

        
        public int Index { get => _index; set { _index = value; Raise(nameof(Text)); } }

        public string Name { get => _name; set { _name = value; Raise(nameof(Text)); } }

        public string Url { get => _url; set { _url = value; Raise(nameof(Text)); } }

        
        public string Text => Index + ". " + (Name.Length == 0 ? "(未命名)" : Name) + "    " + Url;

        public override string ToString() => Text;

        public event PropertyChangedEventHandler? PropertyChanged;

        void Raise(string prop) => PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(prop));
    }

    readonly ObservableCollection<Row> _rows = new();

    
    string _flash = "";

    internal IptvSourceWindow()
    {
        InitializeComponent();
        foreach (var (name, url) in IptvChannels.LoadUser()) _rows.Add(new Row { Name = name, Url = url });
        Renumber();
        SourceList.ItemsSource = _rows;
        UpdateHint();
    }

    
    void Renumber()
    {
        for (int i = 0; i < _rows.Count; i++) _rows[i].Index = i + 1;
    }

    
    string Summary() =>
        $"当前 {_rows.Count} 条自定义源。\n" +
        "· 支持 m3u8 / ts 直播直链；保存后立即生效，无需重启\n" +
        "· 自定义源写入用户目录（不改安装目录），升级 / 重装都不会丢\n" +
        $"· 也可用记事本直接编辑：{IptvChannels.UserPath}";

    
    void UpdateHint() => HintText.Text = _flash.Length > 0 ? _flash : Summary();

    
    bool Validate(out string name, out string url)
    {
        name = NameBox.Text.Trim();
        url = UrlBox.Text.Trim();
        if (url.Length == 0)
        {
            MessageBox.Show(this, "请填写播放地址。", "自定义 IPTV 源", MessageBoxButton.OK, MessageBoxImage.Information);
            return false;
        }
        if (!url.StartsWith("http://", StringComparison.OrdinalIgnoreCase) &&
            !url.StartsWith("https://", StringComparison.OrdinalIgnoreCase))
        {
            MessageBox.Show(this, "播放地址需以 http:// 或 https:// 开头。", "自定义 IPTV 源",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return false;
        }
        if (name.Length == 0)
        {
            try { name = new Uri(url).Host; } catch { name = "IPTV"; }
        }
        return true;
    }

    void Add_Click(object sender, RoutedEventArgs e)
    {
        if (!Validate(out var name, out var url)) return;
        if (_rows.Any(r => string.Equals(r.Url, url, StringComparison.OrdinalIgnoreCase)))
        {
            MessageBox.Show(this, "该地址已在列表里。", "自定义 IPTV 源", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        _rows.Add(new Row { Name = name, Url = url });
        Renumber();
        
        SourceList.SelectedIndex = _rows.Count - 1;
        SourceList.ScrollIntoView(_rows[^1]);
        NameBox.Text = "";
        UrlBox.Text = "";
        _flash = $"✓ 已添加第 {_rows.Count} 条：{name}（共 {_rows.Count} 条，尚未保存）";
        UpdateHint();
    }

    void Update_Click(object sender, RoutedEventArgs e)
    {
        if (SourceList.SelectedItem is not Row sel)
        {
            MessageBox.Show(this, "请先在列表里选中要修改的那条。", "自定义 IPTV 源",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        if (!Validate(out var name, out var url)) return;
        
        if (_rows.Any(r => !ReferenceEquals(r, sel) &&
                           string.Equals(r.Url, url, StringComparison.OrdinalIgnoreCase)))
        {
            MessageBox.Show(this, "该地址已在列表里。", "自定义 IPTV 源", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        sel.Name = name;   
        sel.Url = url;
        _flash = $"✓ 已更新第 {sel.Index} 条：{name}（共 {_rows.Count} 条，尚未保存）";
        UpdateHint();
    }

    void Remove_Click(object sender, RoutedEventArgs e)
    {
        if (SourceList.SelectedItem is not Row sel)
        {
            MessageBox.Show(this, "请先在列表里选中要删除的那条。", "自定义 IPTV 源",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        int no = sel.Index;
        string who = sel.Name;
        _rows.Remove(sel);
        Renumber();
        NameBox.Text = "";
        UrlBox.Text = "";
        _flash = $"✓ 已删除第 {no} 条：{who}（剩 {_rows.Count} 条，尚未保存）";
        UpdateHint();
    }

    void SourceList_SelectionChanged(object sender, System.Windows.Controls.SelectionChangedEventArgs e)
    {
        if (SourceList.SelectedItem is Row sel)
        {
            NameBox.Text = sel.Name;
            UrlBox.Text = sel.Url;
            
            _flash = "";
            UpdateHint();
        }
    }

    

    void ImportToggle_Click(object sender, System.Windows.Input.MouseButtonEventArgs e)
    {
        bool show = ImportPanel.Visibility != Visibility.Visible;
        ImportPanel.Visibility = show ? Visibility.Visible : Visibility.Collapsed;
        ImportToggle.Text = show ? "粘贴 m3u 文本（#EXTINF:-1,频道名 换行 地址）" : "从 m3u 文本导入 ▾";
        if (show) ImportBox.Focus();
    }

    void ImportDo_Click(object sender, RoutedEventArgs e)
    {
        var parsed = IptvChannels.ParseM3uText(ImportBox.Text);
        if (parsed.Count == 0)
        {
            MessageBox.Show(this, "没解析到条目（需要 #EXTINF:-1,频道名 与地址各占一行）。", "自定义 IPTV 源",
                MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }
        int added = 0, dup = 0;
        foreach (var (name, url) in parsed)
        {
            if (_rows.Any(r => string.Equals(r.Url, url, StringComparison.OrdinalIgnoreCase))) { dup++; continue; }
            _rows.Add(new Row { Name = name, Url = url });
            added++;
        }
        Renumber();
        ImportBox.Text = "";
        ImportClose_Click(sender, e);   
        _flash = added > 0
            ? $"✓ 已导入 {added} 条" + (dup > 0 ? $"（跳过 {dup} 条重复）" : "") + $"（共 {_rows.Count} 条，尚未保存）"
            : $"没有新增：{dup} 条地址都已在列表里。";
        UpdateHint();
    }

    void ImportClose_Click(object sender, RoutedEventArgs e)
    {
        ImportPanel.Visibility = Visibility.Collapsed;
        ImportToggle.Text = "从 m3u 文本导入 ▾";
    }

    void Save_Click(object sender, RoutedEventArgs e)
    {
        var list = _rows.Select(r => (r.Name, r.Url)).ToList();
        if (!IptvChannels.SaveUser(list))
        {
            MessageBox.Show(this, $"保存失败（目录不可写？）：\n{IptvChannels.UserPath}", "自定义 IPTV 源",
                MessageBoxButton.OK, MessageBoxImage.Warning);
            return;
        }
        DialogResult = true;
    }

    void Cancel_Click(object sender, RoutedEventArgs e) => DialogResult = false;
}
