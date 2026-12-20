import axiosClient from '../config/axiosClient';

class ChatBotService {
  sendChatMessage(message) {
    const formData = new FormData();
    formData.append('message', message);
    return this.sendChatWithImage(formData);
  }

  async sendChatWithImage(formData) {
    const res = await axiosClient.post('/chat_AI', formData, { noAuth: true });
    return { reply: res.data?.data?.message || res.data?.message || 'Bot không phản hồi' };
  }
}

export default new ChatBotService();
